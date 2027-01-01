package dev.siliconics.network;

import dev.siliconics.core.Seq;
import dev.siliconics.Siliconics;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.JobBoard;
import dev.siliconics.core.net.NetGraph;
import dev.siliconics.core.net.Path;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.sim.Capacity;
import dev.siliconics.core.sim.Demand;
import dev.siliconics.core.sim.Load;
import dev.siliconics.core.storage.StorageIndex;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import org.jspecify.annotations.Nullable;

/**
 * One set of joined devices. It is built again whenever the cabling or the loaded part changes, so never keep one: ask
 * {@link NetDevice#network()} each time. An idle network costs one comparison per tick.
 */
public final class Network {
    private record Due(long tick, NetDevice device) {}
    private long runs;

    public final Networks networks;
    public final long id;
    final long version;
    /** Loaded devices that are on. */
    private final List<NetDevice> devices;
    private final StorageIndex index = new StorageIndex(RecipeFiles::is);
    /** Stores in the order they are filled, and in the order they are emptied. */
    private final List<Mount> mounts = new ArrayList<>(), emptied = new ArrayList<>();
    /** Machines whose drives report to the index. */
    private final Set<NetDevice> joined = new HashSet<>();
    /** For each store, the tick of its last use and the items moved in that tick. */
    private final Map<Mount, long[]> used = new IdentityHashMap<>();
    private final PriorityQueue<Due> queue = new PriorityQueue<>(Comparator.comparingLong(Due::tick));
    private final List<Consumer<StorageIndex.Changes>> watchers = new ArrayList<>();

    private double operations, ramMb;
    private int batch = 1, qubits;
    private boolean computer;
    private double speed = 1, cpuShare = 1, ramShare = 1;
    private double movesNow, movesPerTick, plansMb, spare;
    private long lastLook;
    /** Extra slowdown from outside, such as a hack. 1 for none. */
    private double throttle = 1;
    long nanos;
    /** Whether all its devices are already listed to be joined again. It is replaced then, so this is never cleared. */
    boolean marked;

    Network(Networks networks, long id, long version, List<NetDevice> devices) {
        this.networks = networks; this.id = id; this.version = version; this.devices = devices;
    }

    void start() {
        for (NetDevice d : devices) d.network = this;
        remount();
        measure();
        for (NetDevice d : devices) {
            try {
                d.joined(this);
            } catch (RuntimeException | LinkageError e) {
                d.stopped("Joining", e);
            }
            if (d.due != Long.MAX_VALUE) queue.add(new Due(d.due, d));
        }
    }

    void stop() {
        for (NetDevice d : joined) networks.storage().leave(d);
        for (NetDevice d : devices) if (d.network == this) d.network = null;
    }

    // ------------------------------------------------------------------ members
    private final Map<Class<?>, Object> memos = new java.util.HashMap<>();
    /** Something worked out once from the devices of this network and kept as long as they stay the same. */
    public <T> T memo(Class<T> type, java.util.function.Function<Network, T> make) {
        Object there = memos.get(type);
        if (there == null) memos.put(type, there = make.apply(this));
        return type.cast(there);
    }
    /** Makes {@link #memo} work this out again. */
    public void forget(Class<?> type) { memos.remove(type); }
    public List<NetDevice> devices() { return devices; }
    /** Every device joined by cable, loaded or not. */
    public Set<Long> members() { return networks.graph().networkOf(id); }
    public long now() { return networks.now(); }
    public Access access() { return networks.access(id); }
    public JobBoard jobs() { return networks.jobs(id); }

    public <T> List<T> all(Class<T> type) {
        List<T> out = new ArrayList<>();
        for (NetDevice d : devices) if (type.isInstance(d)) out.add(type.cast(d));
        return out;
    }

    // ------------------------------------------------------------------ storage
    private final Set<NetDevice> shut = new java.util.HashSet<>();
    /** Whether the drives of a device are left out, because whoever placed it may not move things here. */
    public boolean shut(NetDevice d) { return shut.contains(d); }

    private void remount() {
        for (NetDevice d : devices) {
            try {
                List<Mount> stores = d.mounts();
                // What goes on the drives of a player leaves with them, so only those who may take things add drives.
                if (stores.isEmpty() || networks.ownerAllows(d, Right.INSERT) && networks.ownerAllows(d, Right.TAKE)) mounts.addAll(stores);
                else shut.add(d);
            } catch (RuntimeException | LinkageError e) {
                d.stopped("Listing stores", e);
            }
        }
        mounts.sort(Comparator.comparingInt(Mount::priority).reversed());
        emptied.addAll(Seq.reversed(mounts));
        emptied.sort(Comparator.comparingInt(Mount::take).reversed());
        for (Mount m : mounts) {
            if (!m.self()) m.store().each(index::apply);
            else if (joined.add(m.device())) networks.storage().join(m.device(), index);
        }
        index.drain();
    }

    public long count(ResKey key) { return index.count(key); }
    public StorageIndex index() { return index; }

    private List<Mount> foreign = List.of();
    private long foreignAt = -1;
    /** The stores that other mods' storage networks keep. */
    public List<Mount> foreign() {
        if (foreignAt != now()) {
            foreignAt = now();
            foreign = mounts.stream().filter(m -> m.store().foreign()).toList();
        }
        return foreign;
    }
    /** Without what other mods' storage networks keep. */
    public long ownCount(ResKey key) {
        long n = count(key);
        for (Mount m : foreign()) n -= m.store().count(key);
        return Math.max(0, n);
    }

    private List<ResKey> kinds = List.of();
    private long kindsAt = Long.MIN_VALUE;
    /** Every kind of thing held, in an order that lasts, for work that goes through them a few at a time. At most a second old. */
    public List<ResKey> kinds() {
        if (now() - kindsAt < 20 && kinds.size() == index.types()) return kinds;
        kindsAt = now();
        List<ResKey> out = new ArrayList<>(index.types());
        index.each((key, n) -> out.add(key));
        return kinds = out;
    }
    public List<Mount> mounts() { return mounts; }

    /** A store that cannot report its own changes says here what changed. */
    public void stored(ResKey key, long delta) { if (delta != 0) index.apply(key, delta); }

    private static boolean meets(int a, int b) { return a == 0 || b == 0 || a == b; }

    private long limit(@Nullable NetDevice from, int port, Mount m, int vlan, long want) {
        if (want <= 0 || from == null || from == m.device()) return Math.max(0, want);
        Optional<Path> path = networks.graph().path(from.id, port, m.device().id, m.port(), vlan);
        return path.isEmpty() ? 0 : whole ? want : held(networks.meter().allow(path.get(), want, now()), want);
    }

    private long heldAt = -1;
    private long held(long got, long want) {
        if (got < want) { heldAt = now(); holds++; }
        return got;
    }
    /** Whether a link of this network gave less than was asked of it in this tick, so a move that found nothing may only have waited. */
    public boolean linkFull() { return heldAt == now(); }
    private long holds;
    /** Goes up each time a link or a store was too slow for all that was asked of it in one tick. Whoever sees it change may get the rest in the next tick. */
    public long holds() { return holds; }

    private void charge(@Nullable NetDevice from, int port, Mount m, int vlan, long moved) {
        if (from == null || from == m.device()) return;
        networks.graph().path(from.id, port, m.device().id, m.port(), vlan).ifPresent(p -> networks.meter().use(p, whole ? networks.meter().allow(p, moved, now()) : moved, now()));
    }

    /**
     * Puts things into storage: first where the same kind already is, then by priority.
     *
     * @param port the only port of that device they may leave by, or {@link NetGraph#ANY}
     * @param from the device the things enter at, whose links are used, or null for moves that neither cables nor the speed of drives limit, such as setting aside what a job needs
     * @return how much fits. With {@code commit} false nothing changes, and a commit in the same tick takes the same amount.
     */
    public long insert(@Nullable NetDevice from, int port, int vlan, ResKey key, long amount, boolean commit) { return insert(from, port, vlan, key, amount, commit, false); }
    /** @param ours leaves out the storage networks of other mods, for when one of them asks */
    public long insert(@Nullable NetDevice from, int port, int vlan, ResKey key, long amount, boolean commit, boolean ours) {
        return commit ? put(from, port, vlan, key, amount, true, ours) : trial(() -> put(from, port, vlan, key, amount, false, ours));
    }
    public long insert(@Nullable NetDevice from, int vlan, ResKey key, long amount, boolean commit) { return insert(from, NetGraph.ANY, vlan, key, amount, commit); }

    private long put(@Nullable NetDevice from, int port, int vlan, ResKey key, long amount, boolean commit, boolean ours) {
        long left = amount;
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (Mount m : mounts) {
                if (left <= 0) break;
                if (m.device() == from && !m.self() || !meets(vlan, m.vlan()) || (m.store().count(key) > 0) != (pass == 0)) continue;
                if (!m.filter().test(key) || ours && m.store().foreign()) continue;
                long n = move(from, port, m, vlan, key, left, commit, true);
                left -= n;
            }
        }
        return amount - left;
    }

    /** Takes things out of storage, by the number that stores have for it and else from the lowest priority first, so that the preferred stores stay full. */
    public long extract(@Nullable NetDevice from, int port, int vlan, ResKey key, long amount, boolean commit) { return extract(from, port, vlan, key, amount, commit, false); }
    /** @param ours leaves out the storage networks of other mods, for when one of them asks */
    public long extract(@Nullable NetDevice from, int port, int vlan, ResKey key, long amount, boolean commit, boolean ours) {
        return commit ? get(from, port, vlan, key, amount, true, ours) : trial(() -> get(from, port, vlan, key, amount, false, ours));
    }
    public long extract(@Nullable NetDevice from, int vlan, ResKey key, long amount, boolean commit) { return extract(from, NetGraph.ANY, vlan, key, amount, commit); }

    /** Stores behind one link share what it can carry, so a dry run charges the links too and then takes that back. */
    private long trial(LongSupplier run) {
        // A store of this network may be another network, which makes a trial of its own. The first one gives everything back.
        if (networks.meter().trying()) return run.getAsLong();
        networks.meter().beginTrial();
        try { return run.getAsLong(); } finally { networks.meter().endTrial(); }
    }

    /** Puts in all of this or nothing, for things that cannot be split, such as what one bucket holds. */
    public boolean insertWhole(ResKey key, long amount) {
        if (insert(null, 0, key, amount, false) < amount) return false;
        long done = insert(null, 0, key, amount, true);
        if (done < amount) extract(null, 0, key, done, true);
        return done == amount;
    }

    private long get(@Nullable NetDevice from, int port, int vlan, ResKey key, long amount, boolean commit, boolean ours) {
        long left = Math.min(amount, index.count(key));
        long want = left;
        for (Mount m : emptied) {
            if (left <= 0) break;
            if (m.device() == from && !m.self() || !meets(vlan, m.vlan()) || m.store().count(key) <= 0 || ours && m.store().foreign()) continue;
            left -= move(from, port, m, vlan, key, left, commit, false);
        }
        return want - left;
    }

    private long operationsLeft(Mount m) {
        long[] u = used.computeIfAbsent(m, k -> new long[2]);
        if (u[0] != now()) { u[0] = now(); u[1] = 0; }
        return Math.max(0, m.store().opsPerTick() - u[1]);
    }

    private long move(@Nullable NetDevice from, int port, Mount m, int vlan, ResKey key, long amount, boolean commit, boolean in) {
        // Fluids are counted in thousandths of a bucket, and a bucket uses as much of a link as one item.
        long unit = key.kind() == ResKey.Kind.ITEM ? 1 : 1_000;
        long can = in ? m.store().insert(key, amount, false) : m.store().extract(key, amount, false);
        if (can <= 0) return 0;
        long items = limit(from, port, m, vlan, (can + unit - 1) / unit);
        if (from != null && operationsLeft(m) < items && !whole) {
            items = operationsLeft(m);
            holds++;
        }
        can = Math.min(can, items * unit);
        if (can <= 0) return 0;
        if (!commit) {
            if (can < amount) charge(from, port, m, vlan, (can + unit - 1) / unit);
            return can;
        }
        long done = in ? m.store().insert(key, can, true) : m.store().extract(key, can, true);
        if (done <= 0) return 0;
        if (!m.self()) index.apply(key, in ? done : -done);
        if (from != null) {
            long used = (done + unit - 1) / unit;
            charge(from, port, m, vlan, used);
            this.used.get(m)[1] += used;
        }
        return done;
    }

    // ------------------------------------------------------------------ all at once
    private boolean whole;
    /**
     * Runs {@link #insert} or {@link #extract} for a block that does not ask again for what it did not get. The ways through the
     * cables count as ever, but their speed and that of the drives do not: they carry what they can, and the rest goes along.
     */
    public long atOnce(LongSupplier move) {
        boolean was = whole;
        whole = true;
        try { return move.getAsLong(); } finally { whole = was; }
    }
    /** The stores a device can get at by its cables, in the order they are emptied. Good for as long as this network lasts. */
    public List<Mount> within(NetDevice from) {
        return emptied.stream().filter(m -> reaches(from, NetGraph.ANY, m.device(), m.port(), 0)).toList();
    }
    /** How much of a thing some of the stores hold. */
    public long count(List<Mount> stores, ResKey key) {
        if (stores.size() == mounts.size()) return count(key);
        long n = 0;
        for (Mount m : stores) n += m.store().count(key);
        return n;
    }
    /**
     * Takes things for a machine that starts on all of its inputs in the same tick and cannot wait for a part of them. The links
     * carry what they can of it, and the rest goes along all the same.
     *
     * @param stores from {@link #within}
     */
    public long takeAtOnce(NetDevice from, List<Mount> stores, ResKey key, long amount, boolean commit) {
        long left = amount, unit = key.kind() == ResKey.Kind.ITEM ? 1 : 1_000;
        NetDevice before = networks.storage().working();
        if (commit) networks.storage().working(from);
        try {
            for (Mount m : stores) {
                if (left <= 0) break;
                if (m.store().count(key) <= 0) continue;
                long done = m.store().extract(key, left, commit);
                if (done <= 0) continue;
                left -= done;
                if (!commit) continue;
                if (!m.self()) index.apply(key, -done);
                charge(from, NetGraph.ANY, m, 0, limit(from, NetGraph.ANY, m, 0, (done + unit - 1) / unit));
            }
        } finally {
            if (commit) networks.storage().working(before);
        }
        return amount - left;
    }

    // ------------------------------------------------------------------ direct moves
    /** How many items may travel between two devices this tick. 0 if there is no way through. */
    public long allow(NetDevice from, int port, NetDevice to, int toPort, int vlan, long want) {
        if (from == to) return want;
        return networks.graph().path(from.id, port, to.id, toPort, vlan).map(p -> held(networks.meter().allow(p, want, now()), want)).orElse(0L);
    }
    public void use(NetDevice from, int port, NetDevice to, int toPort, int vlan, long moved) {
        if (from != to && moved > 0) networks.graph().path(from.id, port, to.id, toPort, vlan).ifPresent(p -> networks.meter().use(p, moved, now()));
    }
    public boolean reaches(NetDevice from, NetDevice to, int vlan) { return reaches(from, NetGraph.ANY, to, NetGraph.ANY, vlan); }
    public boolean reaches(NetDevice from, int port, NetDevice to, int toPort, int vlan) { return from == to || networks.graph().path(from.id, port, to.id, toPort, vlan).isPresent(); }

    // ------------------------------------------------------------------ speed
    /** Reads what the computers can do and compares it with the work of the last second. */
    private void measure() {
        operations = ramMb = 0;
        batch = 1; qubits = 0; computer = false;
        for (NetDevice d : devices) d.window();
        for (NetDevice d : devices) {
            NetDevice.Compute c = compute(d);
            operations += c.operations(); ramMb += c.ramMb(); qubits += c.qubits();
            batch = Math.max(batch, c.batch());
            computer |= c.operations() > 0;
        }
        // Worlds count as memory taken away, and the computer that had it may be gone before they stop.
        ramMb = Math.max(0, ramMb);
        long passed = Math.max(1, now() - lastLook);
        movesPerTick = movesNow / passed;
        movesNow = 0; lastLook = now();
        plansMb = 0;
        for (var job : jobs().jobs()) plansMb += job.ramMb(networks.sim());
        Capacity have = new Capacity(operations, ramMb, 0);
        Demand need = need();
        speed = Load.speed(computer ? have : null, need, networks.sim());
        cpuShare = need.operations() <= 0 ? 1 : Math.min(1, operations / need.operations());
        spare = Math.max(0, operations - need.operations());
        ramShare = need.ramMb() <= 0 ? 1 : Math.min(1, ramMb / need.ramMb());
    }

    private static NetDevice.Compute compute(NetDevice d) {
        try {
            return d.compute();
        } catch (RuntimeException | LinkageError e) {
            d.stopped("Reading its computing power", e);
            return NetDevice.Compute.NONE;
        }
    }

    private Demand need() {
        double craft = jobs().jobs().size() * networks.operationsPerJob();
        return new Demand(movesPerTick * networks.sim().operationsPerCardMove() + craft, index.types() * networks.sim().mbPerItemType() + plansMb, 0);
    }

    /** 0.05 to 1: the speed of all work, from the shorter of CPU and RAM. */
    public double speed() { return speed * throttle; }
    public void throttle(double factor) { throttle = factor; }
    public boolean hasComputer() { return computer; }
    public double operations() { return operations; }
    public double ramMb() { return ramMb; }
    public double cpuShare() { return cpuShare; }
    public double ramShare() { return ramShare; }
    public Demand demand() { return need(); }
    public int batch() { return batch; }
    public int qubits() { return qubits; }
    /**
     * Operations per tick that jobs may use, after card moves took theirs. CPU time that nothing else wants makes jobs
     * faster, up to a limit, and the free qubits of a running quantum computer add to that without one.
     */
    public double craftOperations() {
        double wanted = jobs().jobs().size() * networks.operationsPerJob();
        if (!computer || wanted <= 0) return 0;
        double base = Math.max(0.05 * wanted, Math.min(wanted, wanted * speed()));
        if (speed() < 1) return base;
        return base + Math.min(spare, wanted * (Networks.BOOST_MOST.get() - 1)) + qubits * Networks.QUBIT_OPERATIONS.get();
    }
    /** Counts work done by cards, in items, towards the load. */
    public void worked(long items) { movesNow += items; }

    // ------------------------------------------------------------------ time
    void schedule(NetDevice d, long tick) {
        if (tick >= d.due) return;
        d.due = tick;
        queue.add(new Due(tick, d));
    }

    /** How many times devices were called since this network formed. An idle network adds almost nothing. */
    public long runs() { return runs; }

    /** Called after every change of the index, at most once per tick. Removed by {@link #unwatch}. */
    public void watch(Consumer<StorageIndex.Changes> watcher) { watchers.add(watcher); }
    public void unwatch(Consumer<StorageIndex.Changes> watcher) { watchers.remove(watcher); }
    /** How many are watching the index, such as open terminals. */
    public int watchers() { return watchers.size(); }

    /** Whether the jobs of this network stopped after an error, until they are tried again. */
    public boolean jobsStopped() { return jobsRetry > Long.MIN_VALUE; }
    private long jobsRetry = Long.MIN_VALUE;
    private boolean watcherLogged;

    /** Whether work was due and none of it was done, because the time had run out before this network's turn. */
    boolean tick(long now, long deadline) {
        long before = runs;
        boolean passed = false;
        while (!queue.isEmpty() && queue.peek().tick() <= now) {
            // Work that does not fit in this tick's time stays in the queue, so a huge base slows itself and not the server.
            // At the deadline is too late: with no time left it is the moment the turn began, and a coarse clock may still show that one.
            long began = System.nanoTime();
            if (began >= deadline) { passed = runs == before; break; }
            Due due = queue.poll();
            NetDevice d = due.device();
            if (d.due != due.tick() || d.network != this) continue;
            d.due = Long.MAX_VALUE;
            // On its way out, a chunk is no longer saved after a change. What a card took from a chest there would come back with it.
            if (!d.level().isLoaded(d.pos())) {
                schedule(d, now + 20);
                continue;
            }
            runs++;
            int next;
            networks.storage().working(d);
            try {
                next = d.work(this, now);
                if (d.stopped) {
                    d.stopped = false;
                    d.recovered();
                }
            } catch (RuntimeException | LinkageError e) {
                // One device that throws must not stop the others, or the server.
                d.stopped("Work", e);
                next = NetDevice.RETRY;
            } finally {
                networks.storage().working(null);
            }
            d.spent += System.nanoTime() - began;
            if (next > 0 && d.network == this) schedule(d, now + next);
        }
        // Jobs keep to the time limit too, but get a turn now and then even if cards use all of it.
        if (!jobsStopped() || now >= jobsRetry) {
            if (!jobs().jobs().isEmpty() && (System.nanoTime() <= deadline || now % 4 == 0)) advanceJobs(now);
        }
        if ((now + id) % 20 == 0) measure();
        if (!watchers.isEmpty()) {
            StorageIndex.Changes changes = index.drain();
            if (!changes.counts().isEmpty()) for (var w : List.copyOf(watchers)) tell(w, changes);
        }
        return passed;
    }

    private void advanceJobs(long now) {
        try {
            networks.craft().advance(this);
            jobsRetry = Long.MIN_VALUE;
        } catch (RuntimeException | LinkageError e) {
            if (!jobsStopped()) {
                Siliconics.LOG.error("The craft jobs of network {} stopped after an error and will try again in {} seconds", id, NetDevice.RETRY / 20, e);
                dev.siliconics.api.Fire.networkFaulted(id, dev.siliconics.api.SiliconicsEvents.Fault.JOBS);
            }
            jobsRetry = now + NetDevice.RETRY;
        }
    }

    private void tell(Consumer<StorageIndex.Changes> watcher, StorageIndex.Changes changes) {
        try {
            watcher.accept(changes);
        } catch (RuntimeException e) {
            if (!watcherLogged) Siliconics.LOG.error("A screen watching network {} failed to take in a change", id, e);
            watcherLogged = true;
        }
    }
}
