package dev.siliconics.automation;

import com.mojang.serialization.Codec;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.comms.Comms;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.OsDrives;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.comms.Mailbox;
import dev.siliconics.core.comms.Refusal;
import dev.siliconics.core.craft.Plan;
import dev.siliconics.core.cron.Clock;
import dev.siliconics.core.cron.Problem;
import dev.siliconics.core.cron.Program;
import dev.siliconics.core.cron.Task;
import dev.siliconics.core.net.NetGraph;
import dev.siliconics.core.os.OsDisk;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.Network;
import dev.siliconics.platform.ResourcePort;
import dev.siliconics.terminal.Terminals;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Runs the jobs on the OS drive of a computer. A script is read once, when it is written, and then costs nothing until it is due. What it moves
 * is spread over ticks, and port plates with a name are the hosts it works on.
 */
public final class Crontab {
    /** How many jobs an OS drive has room for, and how long a script can be. */
    public static final int JOBS = OsDisk.JOBS, LENGTH = 2_000;
    private static final int LOG = 20;
    /** How many pairs of a thing and a host a task tries in one tick before it goes on in the next. */
    private static final int TRIES = 64;
    /** Ticks between two looks at the signal a task waits for, and before a move that found nothing looks once more. */
    private static final int LOOK = 4, REST = 5;
    private static final Codec<List<String>> TEXTS = Codec.STRING.listOf();

    public enum State { EMPTY, READY, RUNNING, DONE, FAILED, BROKEN }
    public record Entry(long time, int job, boolean bad, Component text) {}

    private enum Result { WAIT, OK, FAIL }

    /** The plates and world ports of a network that have a name. Several with the same name work as one host. */
    private record Hosts(Map<String, List<TaskHost>> byName) {
        static Hosts of(Network network) {
            return network.memo(Hosts.class, n -> {
                Map<String, List<TaskHost>> out = new TreeMap<>();
                for (TaskHost p : n.all(TaskHost.class)) if (!p.device().customName().isEmpty()) out.computeIfAbsent(Task.host(p.device().customName()), k -> new ArrayList<>()).add(p);
                return new Hosts(out);
            });
        }
        List<TaskHost> named(String host) { return byName.getOrDefault(host, List.of()); }
    }

    private final Computer computer;
    private final Job[] jobs = new Job[JOBS];
    private final List<Entry> log = new ArrayList<>();
    private long seen = Long.MIN_VALUE;
    private double credit;
    /** Whether the computer was running when last heard of, so that loading the world does not count as a start. */
    private boolean up;
    /** Where the scripts are kept, or null without an OS drive. */
    private @Nullable OsDisk disk;
    /** Scripts from a save older than OS drives, until the computer has put them on one. */
    private List<String> old = List.of();

    public Crontab(Computer computer) {
        this.computer = computer;
        for (int i = 0; i < JOBS; i++) jobs[i] = new Job(i + 1);
    }

    // ------------------------------------------------------------------ the OS drive
    public @Nullable OsDisk disk() { return disk; }
    /** @param start whether jobs that run when the computer starts do so now */
    public void insert(OsDisk disk, boolean start) {
        eject();
        this.disk = disk;
        for (int i = 0; i < JOBS; i++) {
            jobs[i].read(disk.job(i));
            jobs[i].boot = start;
        }
        computer.wake(1);
    }
    public void eject() {
        disk = null;
        for (Job j : jobs) j.read("");
        log.clear();
    }
    /** The scripts an older save had in the computer, once. */
    public List<String> takeOld() {
        List<String> out = old;
        old = List.of();
        return out;
    }

    // ------------------------------------------------------------------ what the screen shows
    public String text(int job) { return jobs[job].text; }
    public State state(int job) { return jobs[job].state; }
    /** The tick of the world's clock at which it runs next, or the smallest number if that clock does not decide it. */
    public long next(int job) { return jobs[job].next; }
    public List<Entry> log() { return log; }
    public List<String> hosts() { return computer.network() == null ? List.of() : List.copyOf(Hosts.of(computer.network()).byName.keySet()); }
    public List<Component> warnings() { return Arrays.stream(jobs).map(j -> j.warning).filter(Objects::nonNull).toList(); }

    public void write(int job, String text) {
        if (disk == null) return;
        String now = text.length() > LENGTH ? text.substring(0, LENGTH) : text;
        if (now.equals(jobs[job].text)) return;
        jobs[job].read(now);
        disk.job(job, now);
        OsDrives.of(computer.level().getServer()).setDirty();
        computer.wake(1);
    }
    /** Starts a job at once, whatever its schedule says. */
    public void run(int job) {
        if (computer.network() == null) return;
        jobs[job].start();
        computer.wake(1);
    }

    /** The clock of the world. Where the sun stands still the computer counts by itself. */
    public long clock() { return clock(computer.level()); }
    public static long clock(ServerLevel level) {
        return level.getGameRules().get(GameRules.ADVANCE_TIME) ? level.getOverworldClockTime() : level.getGameTime();
    }

    // ------------------------------------------------------------------ running
    public void power(boolean on) {
        if (on && !up) for (Job j : jobs) j.boot = true;
        up = on;
        if (!on) for (Job j : jobs) j.stop();
    }

    /** Starts what is due and goes on with what runs. Returns the ticks until it has something to do, or 0 for nothing at all. */
    public int tick(Network network, long now) {
        long clock = clock();
        boolean back = clock < seen;
        seen = clock;
        // A network short of CPU or RAM runs its tasks more slowly, like its cards.
        credit = Math.min(1, credit) + network.speed();
        boolean turn = credit >= 1 - 1e-9;
        if (turn) credit -= 1;
        int gap = 0;
        for (Job j : jobs) {
            if (j.task.isEmpty()) continue;
            gap = sooner(gap, j.due(network, now, clock, back));
            if (j.run == null) continue;
            if (turn && now >= j.run.rest) j.run.advance(network, now);
            if (j.run != null) gap = sooner(gap, Math.max(1, j.run.rest - now));
        }
        return gap;
    }
    private static int sooner(int gap, long other) {
        if (other <= 0) return gap;
        int capped = (int) Math.min(other, 1_200);
        return gap == 0 ? capped : Math.min(gap, capped);
    }

    private void log(Job job, boolean bad, Component text) {
        log.removeIf(e -> e.job == job.number && e.text.equals(text));
        log.add(new Entry(clock(), job.number, bad, text));
        if (log.size() > LOG) log.removeFirst();
    }

    private final class Job {
        final int number;
        String text = "";
        Optional<Task> task = Optional.empty();
        List<Program.Op> program = List.of();
        State state = State.EMPTY;
        /** The tick of the next run, by the clock of the world and by that of the game, or the smallest number if it is not worked out yet. */
        long next = Long.MIN_VALUE, due = Long.MIN_VALUE;
        boolean boot;
        /** Whether there was a signal at the last look, or null before the first. */
        @Nullable Boolean lit;
        @Nullable Run run;
        @Nullable Component warning;

        Job(int number) { this.number = number; }

        void read(String text) {
            this.text = text;
            next = due = Long.MIN_VALUE;
            lit = null;
            run = null;
            warning = null;
            boot = false;
            try {
                task = Task.parse(text);
                state = task.isEmpty() ? State.EMPTY : State.READY;
            } catch (Problem p) {
                task = Optional.empty();
                state = State.BROKEN;
            }
            program = task.map(Program::of).orElse(List.of());
        }

        /** Like a lock file: a job that still runs is not started a second time. */
        void start() {
            if (run != null || task.isEmpty()) return;
            run = new Run(this);
            state = State.RUNNING;
            warning = null;
        }
        void stop() {
            if (run != null) state = State.READY;
            run = null;
            boot = false;
        }

        /** Starts the job if it is time, and returns the ticks until the next look at its schedule. */
        long due(Network network, long now, long clock, boolean back) {
            return switch (task.orElseThrow().when()) {
                case Task.Every every when every.unit().clock() -> {
                    boolean time = !back && next != Long.MIN_VALUE && clock >= next;
                    if (time) start();
                    // After a night that was slept through it runs once, not once for every time it missed.
                    if (time || back || next == Long.MIN_VALUE) next = Clock.next(clock, every.first(), every.period());
                    yield Math.max(1, next - clock);
                }
                case Task.Every every -> {
                    if (due == Long.MIN_VALUE) due = now + every.period();
                    else if (now >= due) {
                        start();
                        due = now + every.period();
                    }
                    yield Math.max(1, due - now);
                }
                case Task.Boot b -> {
                    if (boot) start();
                    boot = false;
                    yield 0;
                }
                case Task.Heard h -> {
                    Mailbox box = disk.mail();
                    Mailbox.Waiting word = box.waiting().get(number - 1);
                    if (word == null) yield 0;
                    // While it still runs the word waits for the next run.
                    if (run != null) yield 1;
                    box.waiting().remove(number - 1);
                    OsDrives.of(computer.level().getServer()).setDirty();
                    if (Comms.stillAccepted(network.networks, disk, word)) start();
                    yield 0;
                }
                case Task.Lit at -> {
                    boolean is = signal(Hosts.of(network).named(at.host()));
                    if (is && Boolean.FALSE.equals(lit)) start();
                    lit = is;
                    yield LOOK;
                }
            };
        }
    }

    private static boolean signal(List<TaskHost> hosts) { return hosts.stream().anyMatch(TaskHost::signalled); }

    /** One run of a job. */
    private final class Run {
        private final Job job;
        private int at;
        /** Whether the last command worked, and whether one failed that no condition has asked about since. */
        private boolean well = true, failed;
        /** The tick before which there is nothing to do. */
        long rest;

        /** What the command at hand came down to, and how far it is. */
        private Task.@Nullable Command doing;
        private long left, moved;
        private int turn, tried;
        private boolean again, full, noRoute;
        private List<ResKey> keys = List.of();
        private @Nullable CompletableFuture<Plan> plan;

        Run(Job job) { this.job = job; }

        void advance(Network n, long now) {
            while (at < job.program.size()) {
                int next = at + 1;
                switch (job.program.get(at)) {
                    case Program.Run r -> {
                        Result result = work(n, r.command(), now);
                        if (result == Result.WAIT) return;
                        well = result == Result.OK;
                        failed |= !well;
                        doing = null;
                        plan = null;
                    }
                    case Program.Unless u -> { if (!holds(n, u.test())) next = u.to(); }
                    case Program.Jump j -> next = j.to();
                }
                at = next;
            }
            job.state = failed ? State.FAILED : State.DONE;
            job.run = null;
        }

        private boolean holds(Network n, Task.Test test) {
            return switch (test) {
                case Task.Count c -> !missing(n, c.in()) && c.compare().test(count(n, c.what(), c.in()), c.amount());
                case Task.HasSignal s -> !missing(n, new Task.Place(s.host(), "")) && signal(Hosts.of(n).named(s.host())) == s.on();
                case Task.Went w -> {
                    // A script that looks after a failure has dealt with it.
                    failed = false;
                    yield well == w.well();
                }
            };
        }

        private Result fail(Component why) {
            log(job, true, why);
            return Result.FAIL;
        }
        private Result done(Component what) {
            log(job, false, what);
            return Result.OK;
        }

        private Result work(Network n, Task.Command command, long now) {
            if (doing instanceof Task.Move m) return move(n, m, now);
            if (doing instanceof Task.Craft c) return craft(n, c);
            return switch (command) {
                case Task.Move m -> begin(n, m, now);
                case Task.Craft c -> order(n, c);
                case Task.Keep k -> {
                    if (missing(n, k.in())) yield Result.FAIL;
                    long have = count(n, k.what(), k.in());
                    if (have >= k.amount()) yield Result.OK;
                    yield k.in().store() ? order(n, new Task.Craft(k.amount() - have, k.what())) : begin(n, new Task.Move(k.amount() - have, k.what(), Task.Place.STORE, k.in()), now);
                }
                case Task.Signal s -> {
                    List<TaskHost> hosts = Hosts.of(n).named(s.host());
                    if (hosts.isEmpty()) yield noHost(s.host());
                    boolean held = false;
                    for (TaskHost p : hosts) held |= p.hold(s.on());
                    if (!held) yield fail(Text.of("tasks.log.no_signal", s.host()));
                    yield done(Text.of(s.on() ? "tasks.log.on" : "tasks.log.off", s.host()));
                }
                case Task.Say s -> {
                    Component text = Component.literal(s.text());
                    if (s.warning()) job.warning = text;
                    log(job, s.warning(), text);
                    yield Result.OK;
                }
                case Task.Mail m -> sent(Comms.mail(computer, job.number, m.to(), m.text()), Text.of("tasks.log.mailed", m.to()), m.to());
                case Task.Send s -> sent(Comms.signal(computer, s.to(), s.word()), Text.of("tasks.log.sent", s.word(), s.to()), s.to());
            };
        }

        private Result sent(@Nullable Refusal why, Component done, String to) { return why == null ? done(done) : fail(Text.of("tasks.log.not_sent", to, Text.of(Comms.key(why)))); }

        private boolean missing(Network n, Task.Place p) {
            if (p.store() || !Hosts.of(n).named(p.host()).isEmpty()) return false;
            noHost(p.host());
            failed = true;
            return true;
        }
        private Result noHost(String host) { return fail(Text.of("tasks.log.no_host", host)); }

        // -------------------------------------------------------------- moving
        private Result begin(Network n, Task.Move m, long now) {
            doing = m;
            left = m.amount();
            moved = 0;
            turn = tried = 0;
            again = false;
            full = false;
            noRoute = false;
            keys = List.of();
            if (m.from().store()) {
                List<ResKey> found = new ArrayList<>();
                Predicate<ResKey> wanted = filter(m.what());
                n.index().each((key, amount) -> { if (amount > 0 && wanted.test(key)) found.add(key); });
                keys = found;
            }
            return move(n, m, now);
        }

        private Result move(Network n, Task.Move m, long now) {
            // Asked for anew each tick, because a host may be taken away while the task runs.
            for (Task.Place p : List.of(m.from(), m.to())) if (missing(n, p)) return Result.FAIL;
            if (!m.to().store() && !n.networks.ownerAllows(computer, Right.TAKE) || !m.from().store() && !n.networks.ownerAllows(computer, Right.INSERT)) return fail(Text.of("plate.why.no_right"));
            List<TaskHost> from = Hosts.of(n).named(m.from().host()), to = Hosts.of(n).named(m.to().host());
            int all = (m.from().store() ? keys.size() : from.size()) * (m.to().store() ? 1 : to.size());
            // Hosts that went away since the last tick leave fewer pairs.
            if (turn >= all) turn = 0;
            long unit = m.what().fluid() ? 1_000 : 1, got = 0;
            long most = Math.min(left, (long) Automation.PROGRAM.get() * (m.what().fluid() ? Automation.FLUID.get() : 1));
            for (int i = 0; i < TRIES && got == 0 && tried < all; i++) {
                got = once(n, m, from, to, turn, most, unit);
                turn = (turn + 1) % all;
                tried = got > 0 ? 0 : tried + 1;
            }
            if (got == 0 && n.linkFull()) full = true;
            if (got > 0) {
                left -= got;
                moved += got;
                again = false;
                n.worked((got + unit - 1) / unit);
            }
            if (left > 0 && tried < all) return Result.WAIT;
            if (left > 0 && !again && all > 0) {
                // Nothing may have moved only because a link was busy, so it looks once more.
                again = true;
                tried = 0;
                rest = now + REST;
                return Result.WAIT;
            }
            if (moved == 0) return fail(Text.of(full ? "tasks.log.full" : noRoute ? "tasks.log.no_route" : "tasks.log.nothing"));
            return done(Text.of(m.what().fluid() ? "tasks.log.moved_fluid" : "tasks.log.moved", Text.count(moved)));
        }

        /** Tries one pair. Hosts take turns, so that several with one name fill and empty evenly. */
        private long once(Network n, Task.Move m, List<TaskHost> from, List<TaskHost> to, int turn, long most, long unit) {
            Predicate<ResKey> wanted = filter(m.what());
            if (m.to().store()) {
                TaskHost p = from.get(turn);
                ResourcePort port = port(p, m.from(), m.what());
                return port == null ? 0 : p.closed(() -> port.take(wanted, most, (key, x, commit) -> n.insert(p.device(), 0, key, x, commit)));
            }
            TaskHost p = to.get(turn % to.size());
            ResourcePort into = port(p, m.to(), m.what());
            int other = turn / to.size();
            if (into == null) return 0;
            if (m.from().store()) return p.closed(() -> into.fill(keys.get(other), most, (key, x, commit) -> n.extract(p.device(), 0, key, x, commit)));
            TaskHost source = from.get(other);
            ResourcePort out = port(source, m.from(), m.what());
            if (out == null || source.same(p) && m.from().side().equals(m.to().side())) return 0;
            long can = Math.min(most, n.allow(source.device(), NetGraph.ANY, p.device(), NetGraph.ANY, 0, (most + unit - 1) / unit) * unit);
            if (can <= 0 && !n.reaches(source.device(), p.device(), 0)) noRoute = true;
            long done = can <= 0 ? 0 : out.move(into, wanted, can);
            n.use(source.device(), NetGraph.ANY, p.device(), NetGraph.ANY, 0, (done + unit - 1) / unit);
            return done;
        }

        // -------------------------------------------------------------- crafting
        private Result order(Network n, Task.Craft c) {
            ResKey key = key(c.what());
            if (!n.networks.ownerAllows(computer, Right.CRAFT)) return fail(Text.of("plate.why.no_right"));
            // Asking again every minute must not pile up the same job.
            if (n.jobs().jobs().stream().anyMatch(j -> !j.isCancelled() && j.want().key().equals(key))) return done(Text.of("tasks.log.already", name(key)));
            doing = c;
            // The terminal limits an order the same way, so a script cannot ask for a plan that never ends.
            plan = n.networks.craft().plan(n, key, Math.min(c.amount(), Terminals.MAX_CRAFT.get()));
            return craft(n, c);
        }
        private Result craft(Network n, Task.Craft c) {
            if (!plan.isDone()) return Result.WAIT;
            Plan p = plan.isCompletedExceptionally() ? null : plan.join();
            Component name = name(key(c.what()));
            if (p != null && n.networks.craft().start(n, p, computer.id()) != null) return done(Text.of("tasks.log.craft", Text.count(c.amount()), name));
            ResKey lacks = p == null ? null : p.missing().keySet().stream().findFirst().orElse(null);
            return fail(lacks == null ? Text.of("tasks.log.cannot", name) : Text.of("tasks.log.lacks", name, name(lacks)));
        }
        private Component name(ResKey key) { return Keys.in(computer.level().registryAccess()).name(key); }
    }

    // ------------------------------------------------------------------ things and places
    private static ResKey key(Task.What what) { return what.fluid() ? ResKey.fluid(what.name()) : ResKey.item(what.name()); }

    private static Predicate<ResKey> filter(Task.What what) {
        ResKey.Kind kind = what.fluid() ? ResKey.Kind.FLUID : ResKey.Kind.ITEM;
        Predicate<ResKey> named = switch (what.match()) {
            case ANY -> key -> true;
            case ID -> key -> key.id().equals(what.name());
            case MOD -> {
                String start = what.name() + ":";
                yield key -> key.id().startsWith(start);
            }
            case TAG -> {
                Identifier id = Identifier.tryParse(what.name());
                if (id == null) yield key -> false;
                if (what.fluid()) {
                    TagKey<Fluid> tag = TagKey.create(Registries.FLUID, id);
                    yield key -> {
                        Fluid f = Keys.fluid(key);
                        return f != null && f.builtInRegistryHolder().is(tag);
                    };
                }
                TagKey<Item> tag = TagKey.create(Registries.ITEM, id);
                yield key -> {
                    Item i = Keys.item(key);
                    return i != null && i.builtInRegistryHolder().is(tag);
                };
            }
        };
        return key -> key.kind() == kind && !RecipeFiles.is(key) && named.test(key);
    }

    private static @Nullable ResourcePort port(TaskHost host, Task.Place place, Task.What what) { return host.port(place.side(), what.fluid()); }

    private static long count(Network n, Task.What what, Task.Place in) {
        long[] have = {0};
        Predicate<ResKey> wanted = filter(what);
        if (in.store()) n.index().each((key, amount) -> { if (wanted.test(key)) have[0] += amount; });
        else for (TaskHost p : Hosts.of(n).named(in.host())) {
            ResourcePort port = port(p, in, what);
            if (port != null) port.each((key, amount) -> { if (wanted.test(key)) have[0] += amount; });
        }
        return have[0];
    }

    // ------------------------------------------------------------------ saving
    public void save(ValueOutput out) {
        out.putBoolean("cron_up", up);
        if (!old.isEmpty()) out.store("jobs", TEXTS, old);
    }
    public void load(ValueInput in) {
        old = in.read("jobs", TEXTS).filter(all -> all.stream().anyMatch(t -> !t.isBlank())).orElse(List.of());
        up = in.getBooleanOr("cron_up", false);
    }
}
