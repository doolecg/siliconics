package dev.siliconics.network;

import dev.siliconics.core.Seq;
import dev.siliconics.Keys;
import dev.siliconics.Packets;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.comms.Limiter;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.craft.Plan;
import dev.siliconics.core.craft.Planner;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.craft.Worker;
import dev.siliconics.sound.Sounds;
import dev.siliconics.terminal.TerminalWire;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.Util;
import java.util.function.ToIntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

/** Plans and runs craft jobs with the recipes that the devices of a network offer. */
public final class CraftRunner {
    /** A device that offers recipes. A fabricator offers {@link Recipe#fabricated} ones, which jobs hand to a {@link Bench}. A machine card offers the rest. */
    public interface Maker {
        List<Recipe> recipes();
        /** All recipes it has, with those that it does not offer just now, for instance for want of a signal. */
        default List<Recipe> known() { return recipes(); }
        /** The recipe sticks in it, for the list of recipe files. */
        default List<ItemStack> sticks() { return List.of(); }
        /** Who gets work first. Makers with the same number take turns. */
        default int priority(Recipe recipe) { return 0; }
        /** {@link #priority} for many recipes in a row, for a maker that would otherwise search all it has for each. */
        default ToIntFunction<Recipe> priorities() { return this::priority; }
        /** Puts the ingredients of one run into the machine, all or nothing. Returns false if it is full. Never called for fabricated recipes. */
        default boolean send(Network network, Recipe recipe) { return false; }
        /** Puts in up to {@code runs} runs at once and returns how many went in. */
        default long send(Network network, Recipe recipe, long runs) {
            long sent = 0;
            while (sent < runs && send(network, recipe)) sent++;
            return sent;
        }
        /** Gives up to {@code max} of a finished product to the job that waits for it. */
        default long collect(ResKey key, long max) { return 0; }
    }

    /** A device that makes fabricated recipes for jobs. */
    public interface Bench extends Worker {
        /** Told each tick what it is making. It hears nothing while it is idle. */
        void making(Job job, Job.Batch batch);
    }

    /** The makers of one recipe. Work goes to the highest priority that has room, and to each of those in turn. */
    private static final class Turns {
        private final TreeMap<Integer, ArrayDeque<Maker>> ranks = new TreeMap<>(Comparator.reverseOrder());

        void add(Maker m, int priority) {
            ArrayDeque<Maker> there = ranks.computeIfAbsent(priority, k -> new ArrayDeque<>());
            if (!there.contains(m)) there.add(m);
        }
        /** Shares the runs out evenly among the makers of the highest priority, and gives what they cannot take to the next. */
        long send(Network n, Recipe recipe, long runs) {
            long sent = 0;
            for (ArrayDeque<Maker> rank : ranks.values()) {
                for (boolean progress = true; progress && sent < runs;) {
                    progress = false;
                    List<Maker> turn = List.copyOf(rank);
                    for (int i = 0; i < turn.size(); i++) {
                        Maker m = turn.get(i);
                        // What one of them does not take goes on to the next, or the last run would wait for a card that only takes results.
                        int others = turn.size() - i;
                        long share = (runs - sent + others - 1) / others;
                        if (share <= 0) break;
                        long got = m.send(n, recipe, share);
                        if (got <= 0) continue;
                        sent += got;
                        progress = true;
                        rank.remove(m);
                        rank.addLast(m);
                    }
                }
            }
            return sent;
        }
    }

    /** Who makes what in one network, so that a job does not ask every machine in every tick. */
    private static final class Index {
        private final long revision;
        private final Map<ResKey, List<Maker>> gives = new HashMap<>();
        private final Map<String, Turns> does = new HashMap<>();
        private final List<Bench> benches;

        private Index(Network n) {
            revision = n.index().markedRevision();
            benches = n.all(Bench.class);
            for (Maker m : n.all(Maker.class)) {
                ToIntFunction<Recipe> priority = m.priorities();
                for (Recipe r : m.known()) {
                    // Jobs make these themselves, so nothing is sent for them.
                    if (r.fabricated()) continue;
                    does.computeIfAbsent(name(r), k -> new Turns()).add(m, priority.applyAsInt(r));
                    add(gives, r.result().key(), m);
                    r.extras().forEach(e -> add(gives, e.key(), m));
                }
            }
        }
        private static <K> void add(Map<K, List<Maker>> to, K key, Maker m) {
            List<Maker> there = to.computeIfAbsent(key, k -> new ArrayList<>());
            if (there.isEmpty() || Seq.last(there) != m) there.add(m);
        }
        /** Players type the name of a machine group, so capitals make no difference. */
        private static String name(Recipe r) { return r.id() + "|" + r.maker().toLowerCase(Locale.ROOT) + (r.setting() > 0 ? "|" + r.setting() : ""); }

        static Index of(Network n) {
            Index known = n.memo(Index.class, Index::new);
            // A recipe file came or went. Cards and cables make a new network anyway.
            if (known.revision == n.index().markedRevision()) return known;
            n.forget(Index.class);
            return n.memo(Index.class, Index::new);
        }
    }
    /** Ticks between two looks into all machines for what jobs wait for. Each look asks every maker of every awaited thing. */
    private static final int COLLECT_EVERY = 4;
    private static final class Looked { long at = Long.MIN_VALUE / 2; }

    /** Makers that hold things which were handed to them and which their recipes may not name. */
    private record Holders(Set<Maker> all) {}

    /** Call after the recipes of a maker changed without its network being built again. */
    public static void changed(@Nullable Network n) { if (n != null) n.forget(Index.class); }
    /** Call when a maker got something that a job may wait for. It is asked until it says there is nothing left. */
    public static void holds(Network n, Maker m) { n.memo(Holders.class, x -> new Holders(new LinkedHashSet<>())).all.add(m); }
    public static void holdsNothing(Network n, Maker m) { n.memo(Holders.class, x -> new Holders(new LinkedHashSet<>())).all.remove(m); }

    /** Who ordered a job, and where. Not saved: after a restart a job ends without a word. */
    private record Orderer(UUID player, ServerLevel level, BlockPos pos) {}

    private final Networks networks;
    private final Map<Job, Orderer> ordered = new WeakHashMap<>();

    CraftRunner(Networks networks) { this.networks = networks; }

    /** Each plan copies what the network holds, and one that began cannot be stopped, so nobody may ask for them without end. */
    private static final int PLANS = 120;
    private final Limiter<UUID> planners = new Limiter<>();
    /** Whether this player may have one more plan worked out now. Ask once for each plan. */
    public boolean mayPlan(Player by) { return planners.take(by.getUUID(), PLANS, networks.now()); }

    public List<Maker> makers(Network n) { return n.all(Maker.class); }

    /** All recipes of a network, by what they make. Safe to read from another thread. */
    public Map<ResKey, List<Recipe>> book(Network n) {
        Map<ResKey, List<Recipe>> out = new HashMap<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Maker m : makers(n)) for (Recipe r : m.recipes()) {
            if (!seen.add(Index.name(r))) continue;
            List<Recipe> ways = out.computeIfAbsent(r.result().key(), k -> new ArrayList<>());
            // One that needs nothing from storage for the machine's setting is tried before one that does.
            if (r.setting() > 0) ways.add(0, r);
            else ways.add(r);
        }
        return out;
    }

    /** What {@link #craftable} found, and the index of makers it was made from. It goes when the network is built again. */
    private static final class Craftable {
        long at = Long.MIN_VALUE;
        @Nullable Index from;
        Set<ResKey> keys = Set.of();
        boolean failed;
    }

    /**
     * What the network has a recipe for, for the lists of terminals. It is worked out again when a recipe file or stick came or
     * went, which is when the index of makers is made again, and otherwise once a second, which is as often as a card can switch
     * its recipes on or off without telling anyone.
     */
    public Set<ResKey> craftable(Network n) {
        Craftable c = n.memo(Craftable.class, x -> new Craftable());
        Index now = Index.of(n);
        if (c.from != now || n.now() - c.at >= 20 || n.now() < c.at) {
            c.from = now;
            c.at = n.now();
            try {
                c.keys = Set.copyOf(book(n).keySet());
                c.failed = false;
            } catch (RuntimeException e) {
                // Open terminals ask this in every tick of their player, where an error would stop the server. The last list stays.
                if (!c.failed) Siliconics.LOG.error("The recipes of network {} could not be read", n.id, e);
                c.failed = true;
            }
        }
        return c.keys;
    }

    /** Books up to this many results are small enough for the quantum planner to finish inside a tick. */
    private static final int QUICK_BOOK = 256;

    /**
     * Plans away from the server thread. With a working QPU the plan takes the cheapest way, and a small book is planned at once.
     * A plan that throws is logged and comes back as a failed future, so that the terminal can say so.
     */
    public CompletableFuture<Plan> plan(Network n, ResKey want, long amount) { return plan(n, want, amount, null); }

    /** @param own a recipe that this plan may use as well as those of the network, and before them */
    public CompletableFuture<Plan> plan(Network n, ResKey want, long amount, @Nullable Recipe own) { return plan(n, want, amount, own, false); }

    public CompletableFuture<Plan> plan(Network n, ResKey want, long amount, @Nullable Recipe own, boolean background) {
        try {
            Map<ResKey, List<Recipe>> book = book(n);
            if (own != null) {
                List<Recipe> ways = book.computeIfAbsent(own.result().key(), k -> new ArrayList<>());
                ways.removeIf(r -> Index.name(r).equals(Index.name(own)));
                ways.add(0, own);
            }
            Map<ResKey, Long> stock = new HashMap<>();
            n.index().each(stock::put);
            boolean quantum = n.qubits() > 0;
            Supplier<Plan> work = quantum
                    ? () -> Planner.cheapest(want, amount, k -> stock.getOrDefault(k, 0L), k -> book.getOrDefault(k, List.of()), r -> 1)
                    : () -> Planner.plan(want, amount, k -> stock.getOrDefault(k, 0L), k -> book.getOrDefault(k, List.of()));
            // The greedy search over a pack-sized book could hold up the tick, so only a small one is done here.
            if (!background && quantum && book.size() <= QUICK_BOOK) return CompletableFuture.completedFuture(work.get());
            return CompletableFuture.supplyAsync(work, Util.backgroundExecutor())
                    .whenComplete((p, e) -> { if (e != null) Siliconics.LOG.error("Craft planning failed for {}", want, e); });
        } catch (RuntimeException e) {
            Siliconics.LOG.error("Craft planning failed for {}", want, e);
            return CompletableFuture.failedFuture(e);
        }
    }

    /** Takes the ingredients out of the network and starts. Returns null and changes nothing if something has gone since the plan was made. */
    public @Nullable Job start(Network n, Plan plan) { return start(n, plan, n.id); }

    /** @param from the device that the order is given at */
    public @Nullable Job start(Network n, Plan plan, long from) {
        if (!plan.canStart()) return null;
        for (var e : plan.used().entrySet()) if (n.extract(null, 0, e.getKey(), e.getValue(), false) < e.getValue()) return null;
        Map<ResKey, Long> held = new HashMap<>();
        plan.used().forEach((k, amount) -> held.put(k, n.extract(null, 0, k, amount, true)));
        // A block of another mod may give less than it said. What did come out goes back, and the plan is made again.
        if (plan.used().entrySet().stream().anyMatch(e -> held.get(e.getKey()) < e.getValue())) {
            held.forEach((key, amount) -> {
                long back = n.insert(null, 0, key, amount, true);
                if (back < amount) Siliconics.LOG.error("{} of {} found no room in network {} after an order that could not start", amount - back, key, n.id);
            });
            return null;
        }
        Job job = new Job(plan, held);
        job.origin(networks.computerNear(from));
        n.jobs().add(job);
        networks.setDirty();
        dev.siliconics.api.Fire.jobStarted(n, job);
        return job;
    }

    /** Call for a job that a player ordered, who is then told when it is done. */
    public void ordered(Job job, ServerPlayer by, ServerLevel level, BlockPos pos) { ordered.put(job, new Orderer(by.getUUID(), level, pos.immutable())); }

    /** An orderer who has left the game is not there to be told, so the place of the order sounds. */
    private void finished(Job job, Orderer order) {
        ServerPlayer player = order.level.getServer().getPlayerList().getPlayer(order.player);
        if (player == null) {
            Sounds.play(order.level, order.pos, Sounds.CHIME);
            return;
        }
        Sounds.tell(player, Sounds.CHIME);
        Packets.send(player, "crafted", buf -> {
            TerminalWire.writeKey(buf, job.want().key());
            buf.writeVarLong(job.want().amount());
        });
    }

    public void cancel(Network n, Job job) {
        job.cancel(host(n, true));
        networks.setDirty();
    }

    /**
     * Ends a job that no machine can carry on. What it holds goes back to storage, and to the ground where that has no room.
     * What cannot lie on the ground, such as a fluid, comes back as a cancelled job that still holds it, or null.
     */
    @Nullable Job abandon(@Nullable Network n, Job job, ServerLevel level, BlockPos pos) {
        ordered.remove(job);
        if (n != null) cancel(n, job);
        Keys keys = Keys.in(level.registryAccess());
        // As it would be saved, which counts what a fabricator has on its bed.
        Job.Saved was = job.save();
        Map<ResKey, Long> rest = new HashMap<>();
        was.held().forEach((key, amount) -> {
            ItemStack one = key.kind() == ResKey.Kind.ITEM ? keys.stack(key, 1) : ItemStack.EMPTY;
            // An item of a mod that was taken out cannot lie on the ground either.
            if (one.isEmpty()) rest.put(key, amount);
            else for (long left = amount; left > 0; left -= one.getMaxStackSize())
                Block.popResource(level, pos, one.copyWithCount((int) Math.min(left, one.getMaxStackSize())));
        });
        return rest.isEmpty() ? null : Job.load(new Job.Saved(was.want(), List.of(), was.totalRuns(), rest, Map.of(), 0, true, 0, 0));
    }

    void advance(Network n) {
        List<Job> before = dev.siliconics.api.Fire.jobsBefore(n);
        List<Job> awaited = ordered.isEmpty() ? List.of() : n.jobs().jobs().stream().filter(ordered::containsKey).toList();
        // Counted from the last look and not by the clock, as jobs of a slow network get a turn only on some ticks.
        Looked looked = n.memo(Looked.class, x -> new Looked());
        boolean look = n.now() - looked.at >= COLLECT_EVERY;
        if (look) looked.at = n.now();
        n.jobs().advance(n.craftOperations(), n.batch(), host(n, look));
        for (Job job : n.jobs().jobs()) for (Job.Batch batch : job.batches()) if (batch.worker() instanceof Bench b) b.making(job, batch);
        networks.setDirty();
        dev.siliconics.api.Fire.jobsAfter(n, before);
        for (Job job : awaited) {
            if (!job.isDone()) continue;
            Orderer order = ordered.remove(job);
            if (!job.isCancelled()) finished(job, order);
        }
    }

    /** @param look whether to ask the machines. What a maker was handed is collected either way. */
    private Job.Host host(Network n, boolean look) {
        Index index = Index.of(n);
        Set<Maker> holders = n.memo(Holders.class, x -> new Holders(new LinkedHashSet<>())).all;
        return new Job.Host() {
            @Override public long store(ResKey key, long amount) { return n.insert(null, 0, key, amount, true); }
            @Override public boolean send(Recipe recipe) {
                // Found by name: a planned recipe names one choice for each ingredient, so it is not equal to the one offered.
                return send(recipe, 1) > 0;
            }
            @Override public long send(Recipe recipe, long runs) {
                Turns makers = index.does.get(Index.name(recipe));
                return makers == null ? 0 : makers.send(n, recipe, runs);
            }
            @Override public long collect(ResKey key, long max) {
                long got = 0;
                if (!holders.isEmpty()) for (Maker m : List.copyOf(holders)) { if (got >= max) break; got += m.collect(key, max - got); }
                if (look) for (Maker m : index.gives.getOrDefault(key, List.of())) { if (got >= max) break; got += m.collect(key, max - got); }
                return got;
            }
            @Override public List<Bench> workers() { return index.benches; }
        };
    }
}
