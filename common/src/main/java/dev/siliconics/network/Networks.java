package dev.siliconics.network;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Config;
import dev.siliconics.Hooks;
import dev.siliconics.Saves;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.net.Device;
import dev.siliconics.core.net.LinkMeter;
import dev.siliconics.core.net.NetGraph;
import dev.siliconics.core.net.PortRef;
import dev.siliconics.core.net.Run;
import dev.siliconics.core.security.Access;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.sim.SimSettings;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.craft.JobBoard;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

/** Every network of one world: the cabling, who owns what, and the running {@link Network}s of the loaded part. */
public final class Networks extends Saves.Data {
    private static final Config.Option<Double> ITEMS_PER_GB = Config.number("network.itemsPerGb", 16.0, 0.1, 10_000, "Items per tick that 1 Gb of link speed carries.");
    private static final Config.Option<Double> TICK_BUDGET_MS = Config.number("network.tickBudgetMs", 2.0, 0.1, 50, "Milliseconds per tick one network may use. Work beyond it waits for the next tick.");
    private static final Config.Option<Double> JOB_OPERATIONS = Config.number("computer.operationsPerJob", 40.0, 1, 100_000, "CPU operations per tick that one craft job uses at full speed. A craft step costs 20.");
    static final Config.Option<Double> TOTAL_BUDGET_MS = Config.number("network.totalBudgetMs", 20.0, 0.1, 50, "Milliseconds per tick that all networks together may use. They share it equally, and work beyond it waits for the next tick.");
    static final Config.Option<Double> BOOST_MOST = Config.number("computer.boostMost", 8.0, 1, 1_000, "How many times its normal speed a craft job may go on CPU time that nothing else needs.");
    public static final Config.Option<Integer> FABRICATOR_TICKS = Config.number("crafting.fabricatorTicks", 10, 0, 12_000, "Ticks a fabricator without speed modules takes for one craft. 0 crafts at once, as fast as the computers allow.");
    static final Config.Option<Double> QUBIT_OPERATIONS = Config.number("quantum.craftOperationsPerQubit", 40.0, 0, 100_000, "Operations per tick that each free qubit of a running quantum computer adds to craft jobs, shared among them.");

    /** What is known about a device, also while it is unloaded. */
    public record Entry(long id, GlobalPos pos, int slot, String kind, String name, UUID owner) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("id").forGetter(Entry::id), GlobalPos.CODEC.fieldOf("pos").forGetter(Entry::pos),
                Codec.INT.fieldOf("slot").forGetter(Entry::slot), Codec.STRING.fieldOf("kind").forGetter(Entry::kind),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Entry::name), UUIDUtil.CODEC.fieldOf("owner").forGetter(Entry::owner)).apply(i, Entry::new));
    }

    private record Saved(long nextDevice, int nextRun, List<Entry> entries, List<RunInfo> runs, NetGraph.Snapshot graph, Map<Long, Access> access, Map<Long, JobBoard> jobs, Map<UUID, JobBoard> waiting) {}
    private static final Codec<Map<Long, JobBoard>> JOBS = Codec.unboundedMap(GraphCodecs.ID, CraftCodecs.BOARD);
    private static final Codec<Map<UUID, JobBoard>> WAITING = Codec.unboundedMap(UUIDUtil.STRING_CODEC, CraftCodecs.BOARD);
    private static final Codec<Saved> SAVED = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("next_device").forGetter(Saved::nextDevice), Codec.INT.fieldOf("next_run").forGetter(Saved::nextRun),
            Saves.list(Entry.CODEC).fieldOf("devices").forGetter(Saved::entries), Saves.list(RunInfo.CODEC).fieldOf("runs").forGetter(Saved::runs),
            GraphCodecs.SNAPSHOT.fieldOf("graph").forGetter(Saved::graph),
            Codec.unboundedMap(GraphCodecs.ID, GraphCodecs.ACCESS).optionalFieldOf("access", Map.of()).forGetter(Saved::access),
            JOBS.optionalFieldOf("jobs", Map.of()).forGetter(Saved::jobs),
            WAITING.optionalFieldOf("waiting", Map.of()).forGetter(Saved::waiting)
    ).apply(i, Saved::new));
    private static final Codec<Networks> CODEC = SAVED.xmap(Networks::new, Networks::toSave);
    private static final Saves.File<Networks> FILE = Saves.file("networks", Networks::new, CODEC);

    private static @Nullable MinecraftServer currentServer;
    private static @Nullable Networks current;

    private long nextDevice = 1;
    private int nextRun = 1;
    private final Map<Long, Entry> entries = new HashMap<>();
    private final Map<Integer, RunInfo> runs = new HashMap<>();
    private final Map<Long, Access> access = new HashMap<>();
    private final Map<Long, JobBoard> jobs = new HashMap<>();
    /** What is left of orders whose whole network was taken away and cannot drop, such as fluids. By the owner, until they place a device again. */
    private final Map<UUID, JobBoard> waiting = new HashMap<>();
    private final NetGraph graph;

    private final Map<Long, NetDevice> live = new HashMap<>();
    private final Map<Long, Network> running = new HashMap<>();
    private final Set<Long> stale = new LinkedHashSet<>();
    private final List<BlockEntity> arriving = new ArrayList<>();
    private LinkMeter meter = new LinkMeter(ITEMS_PER_GB.get(), 40);
    private SimSettings sim = SimSettings.DEFAULT;
    private MinecraftServer server;
    private Storage storage;
    private final PowerGrid power = new PowerGrid(this);
    private final CraftRunner craft = new CraftRunner(this);
    private long now;

    private Networks() {
        graph = new NetGraph(this::acceptsFibre);
        graph.limitPorts(this::portGb);
    }

    private Networks(Saved s) {
        nextDevice = s.nextDevice; nextRun = s.nextRun;
        s.entries.forEach(e -> entries.put(e.id, e));
        s.runs.forEach(r -> runs.put(r.id(), r));
        access.putAll(s.access);
        jobs.putAll(s.jobs);
        waiting.putAll(s.waiting);
        // Nothing is loaded yet. Each device comes up again as its chunk loads.
        graph = NetGraph.fromSnapshot(s.graph);
        graph.limitFibre(this::acceptsFibre);
        graph.limitPorts(this::portGb);
        for (Entry e : s.entries) graph.setUp(e.id, false);
    }

    private Saved toSave() {
        jobs.values().removeIf(b -> b.jobs().isEmpty());
        waiting.values().removeIf(b -> b.jobs().isEmpty());
        return new Saved(nextDevice, nextRun, List.copyOf(entries.values()), List.copyOf(runs.values()), graph.snapshot(), Map.copyOf(access), Map.copyOf(jobs), Map.copyOf(waiting));
    }

    @Override protected Supplier<DataResult<Tag>> frozen(DynamicOps<Tag> ops) {
        Saved now = toSave(), still = new Saved(now.nextDevice, now.nextRun, now.entries, now.runs, now.graph, now.access, Map.of(), Map.of());
        // Jobs go on changing, so they alone are written out here.
        Tag jobs = now.jobs.isEmpty() ? null : JOBS.encodeStart(ops, now.jobs).getOrThrow();
        Tag waiting = now.waiting.isEmpty() ? null : WAITING.encodeStart(ops, now.waiting).getOrThrow();
        return () -> SAVED.encodeStart(ops, still).map(body -> {
            if (jobs != null) ((CompoundTag) body).put("jobs", jobs);
            if (waiting != null) ((CompoundTag) body).put("waiting", waiting);
            return body;
        });
    }

    public static void register() {
        Balance.register();
        Storage.register();
        // Before the first tick, so that the journal is read before any chunk is saved again.
        Hooks.SERVER_STARTED.add(Networks::of);
        Hooks.SERVER_TICK.add(server -> of(server).tick());
        Hooks.SERVER_CONFIG_RELOADED.add(server -> of(server).reloadConfig());
        Hooks.SERVER_STOPPING.add(server -> { currentServer = null; current = null; });
    }

    /** The networks as they are saved, for reading them back. */
    public static Networks saved(DimensionDataStorage files) { return FILE.of(files, null); }

    /** The networks of this world. */
    public static Networks of(MinecraftServer server) {
        if (currentServer == server && current != null) return current;
        Networks n = FILE.of(server);
        n.server = server;
        if (n.storage == null) n.storage = Storage.of(server);
        n.meter = new LinkMeter(ITEMS_PER_GB.get(), 40);
        n.sim = Balance.sim();
        currentServer = server;
        return current = n;
    }

    public MinecraftServer server() { return server; }
    /** Change this only through {@link Networks}, so that runs, saved data and blocks stay in step. */
    public NetGraph graph() { return graph; }
    public LinkMeter meter() { return meter; }
    public Storage storage() { return storage; }
    public SimSettings sim() { return sim; }
    public PowerGrid power() { return power; }
    public CraftRunner craft() { return craft; }
    public double operationsPerJob() { return JOB_OPERATIONS.get(); }
    /** Server ticks since the world started, also across restarts. */
    public long now() { return now; }

    private boolean acceptsFibre(PortRef p) {
        NetDevice d = live.get(p.device());
        return d != null && d.takesFibre(p.port());
    }

    private double portGb(PortRef p) {
        NetDevice d = live.get(p.device());
        return d == null ? Double.POSITIVE_INFINITY : d.portGb(p.port());
    }

    // ------------------------------------------------------------------ devices
    public @Nullable Entry entry(long id) { return entries.get(id); }
    /** The device if it is loaded. */
    public @Nullable NetDevice device(long id) { return live.get(id); }
    public Collection<Entry> entries() { return entries.values(); }
    /** A number no device has or will have, for something else that needs an address of its own. */
    public long newNumber() { setDirty(); return nextDevice++; }
    public Collection<NetDevice> loaded() { return live.values(); }

    private void reloadConfig() {
        if (Saves.halted(server)) return;
        meter.itemsPerGb(ITEMS_PER_GB.get(), server.overworld().getGameTime());
        storage.vault().settings(Balance.storage());
        SimSettings next = Balance.sim();
        if (!next.equals(sim)) {
            sim = next;
            live.values().forEach(NetDevice::simulationChanged);
            stale.addAll(live.keySet());
        }
        power.changed();
    }

    /** Call from {@code setLevel} of a block entity with devices. They join at the next tick, when the chunk is complete. */
    public static void arrive(BlockEntity host) {
        if (host.getLevel() instanceof ServerLevel level) {
            Networks n = of(level.getServer());
            synchronized (n.arriving) { n.arriving.add(host); }
        }
    }

    /** Joins all devices of a block entity right away. Calling it twice does no harm. */
    public void attach(BlockEntity host) {
        if (!(host instanceof DeviceHost h) || host.isRemoved() || !(host.getLevel() instanceof ServerLevel)) return;
        h.devices(this::attach);
    }

    public void attach(NetDevice d) {
        // A device that joined an empty state would be given a new id, and the file that was refused would no longer know it.
        if (Saves.halted(server)) return;
        NetDevice there = live.get(d.id);
        if (there == d) return;
        GlobalPos pos = GlobalPos.of(d.level().dimension(), d.pos());
        Entry known = entries.get(d.id);
        // A copied block carries the id of the original. The copy starts afresh.
        if (d.id == 0 || there != null || known == null || !known.pos.equals(pos) && !left(d.id, known.pos) || known.slot != d.slot && known.slot != d.formerSlot) {
            d.id = nextDevice++;
            known = null;
        }
        int ports = d.powerPorts() > 0 ? NetDevice.POWER_PORT + d.powerPorts() : d.ports();
        if (graph.device(d.id) == null) graph.addDevice(new Device(d.id, d.role(), ports));
        live.put(d.id, d);
        entries.put(d.id, new Entry(d.id, pos, d.slot, d.kind(), d.customName(), known == null ? owner(d.host) : known.owner));
        graph.setUp(d.id, d.on());
        d.host.setChanged();
        touched(d.id);
        power.changed();
        d.attached();
        watch.changed(this, d);
        // Only a device that is new takes them, not one that comes back with its chunk.
        JobBoard kept = known == null ? waiting.remove(entries.get(d.id).owner) : null;
        if (kept != null) {
            jobs(d.id).takeAll(kept);
            setDirty();
        }
    }

    /** Whether a device has gone from a place that can be looked at: the block was moved, not copied. */
    private boolean left(long id, GlobalPos was) {
        ServerLevel level = server.getLevel(was.dimension());
        if (level == null || !level.isLoaded(was.pos())) return false;
        boolean[] there = {false};
        if (level.getBlockEntity(was.pos()) instanceof DeviceHost h) h.devices(d -> there[0] |= d.id == id);
        return !there[0];
    }

    /** Puts a run where its blocks have gone. What it joins stays the same. */
    public void moveRun(RunInfo next) {
        runs.put(next.id(), next);
        setDirty();
    }

    private static UUID owner(BlockEntity host) { return host instanceof Owned o && o.owner() != null ? o.owner() : Access.NOBODY; }

    /** Call from {@code setRemoved}: the block left the world or its chunk was unloaded. Cables stay. */
    public static void leave(BlockEntity host) {
        if (current == null || !(host.getLevel() instanceof ServerLevel) || !(host instanceof DeviceHost h)) return;
        h.devices(current::detach);
    }

    public void detach(NetDevice d) {
        if (live.get(d.id) != d) return;
        // While it is still listed, so that the rest of its network is rebuilt without it.
        touched(d.id);
        live.remove(d.id);
        graph.setUp(d.id, false);
        power.changed();
    }

    /**
     * Call before devices are removed together, while their drives are still in. Where they are the whole of a network, nobody is
     * left to carry on with its jobs, so what those hold goes back.
     */
    public void leaving(Collection<NetDevice> going) {
        Set<Long> ids = going.stream().map(NetDevice::id).collect(java.util.stream.Collectors.toSet());
        for (NetDevice d : going) {
            if (d.id == 0 || !ids.containsAll(graph.networkOf(d.id))) continue;
            JobBoard board = jobs.remove(graph.networkId(d.id));
            if (board == null) continue;
            UUID owner = entries.get(d.id).owner;
            for (Job job : List.copyOf(board.jobs())) {
                Job rest = craft().abandon(d.network, job, d.level(), d.pos());
                if (rest != null) waiting.computeIfAbsent(owner, k -> new JobBoard()).add(rest);
            }
            setDirty();
        }
    }

    /** Call from {@code preRemoveSideEffects}: the device is gone for good. Cuts every run that ends at it. */
    public void remove(NetDevice d) {
        if (d.id == 0 || !entries.containsKey(d.id)) return;
        // Asked before its cables are cut, which leaves it alone with the jobs of its network.
        Set<Long> before = graph.networkOf(d.id);
        long network = graph.networkId(d.id);
        leaving(List.of(d));
        for (Run r : List.copyOf(graph.runsOf(d.id))) {
            if (r.a().device() == d.id || r.b().device() == d.id) cut(r.id(), d.level(), d.pos(), true);
            else unplug(r.id(), d.id);
        }
        Access rights = access.remove(d.id);
        JobBoard board = jobs.remove(d.id);
        live.remove(d.id);
        entries.remove(d.id);
        if (d.network != null) { stale.add(d.network.id); }
        graph.removeDevice(d.id);
        // The oldest device carries the rights and jobs of its network. The next oldest takes over.
        if (network == d.id) before.stream().filter(id -> id != d.id).min(Long::compare).ifPresent(next -> {
            if (rights != null) access.putIfAbsent(next, rights);
            if (board != null) jobs.computeIfAbsent(next, k -> new JobBoard()).takeAll(board);
        });
        List<Long> rest = before.stream().filter(id -> id != d.id).sorted().toList();
        // A job whose computer is gone stays in the part that it was listed under.
        if (!rest.isEmpty()) sendHome(rest.getFirst());
        for (long id : rest) touched(id);
        power.changed();
        setDirty();
        watch.removed(this, d.id);
        d.id = 0;
        d.network = null;
    }

    void deviceChanged(NetDevice d) {
        if (live.get(d.id) != d) return;
        Entry e = entries.get(d.id);
        entries.put(d.id, new Entry(d.id, e.pos, d.slot, d.kind(), d.customName(), e.owner));
        graph.setUp(d.id, d.on());
        // A player who changes a device that stopped after an error gets it tried again at once.
        if (d.crashed() != null) d.wake(1);
        // The speed of its ports may be what changed.
        graph.changed(d.id);
        touched(d.id);
        power.changed();
        watch.changed(this, d);
    }

    void portsChanged(NetDevice d) {
        if (live.get(d.id) != d) return;
        int ports = d.powerPorts() > 0 ? NetDevice.POWER_PORT + d.powerPorts() : d.ports();
        for (Run r : List.copyOf(graph.runsOf(d.id))) {
            for (PortRef p : List.of(r.a(), r.b())) if (p.device() == d.id && !exists(d, p.port(), r.type().carriesData())) cut(r.id(), d.level(), d.pos(), true);
        }
        graph.resize(d.id, ports);
        touched(d.id);
    }

    private static boolean exists(NetDevice d, int port, boolean data) {
        return data ? port < d.ports() : port >= NetDevice.POWER_PORT && port < NetDevice.POWER_PORT + d.powerPorts();
    }

    public void setPortVlan(NetDevice d, int port, int vlan) { graph.setPortVlan(new PortRef(d.id, port), vlan); touched(d.id); }
    public void setRouterJoins(NetDevice d, Set<Integer> vlans) { graph.setRouterJoins(d.id, vlans); touched(d.id); }
    /** Joins two devices without a cable. Use an id from {@link #newRunId} and keep it. */
    public void bridge(int id, NetDevice a, NetDevice b, double gb) {
        graph.removeBridge(id);
        touched(a.id); touched(b.id);
        long ta = graph.networkId(a.id), tb = graph.networkId(b.id);
        graph.addBridge(id, a.id, b.id, gb);
        // Jobs go on while the two are one. Rights stay where they are, so that a split gives each side its own back.
        moveJobs(ta); moveJobs(tb);
        touched(a.id);
        setDirty();
    }
    public void bridgeSpeed(int id, NetDevice a, double gb) { graph.setBridgeSpeed(id, gb); touched(a.id); }
    public void unbridge(int id, NetDevice... ends) {
        for (NetDevice d : ends) touched(d.id);
        NetGraph.Bridge bridge = graph.bridge(id);
        long network = bridge == null ? 0 : graph.networkId(bridge.a());
        graph.removeBridge(id);
        sendHome(network);
        for (NetDevice d : ends) touched(d.id);
    }

    // ------------------------------------------------------------------ runs
    public @Nullable RunInfo run(int id) { return runs.get(id); }
    public Collection<RunInfo> runs() { return runs.values(); }
    public int newRunId() { setDirty(); return nextRun++; }

    /** The first free port for this kind of cable. */
    public OptionalInt freePort(NetDevice d, dev.siliconics.core.CableType type) {
        Set<Integer> used = new java.util.HashSet<>();
        for (Run r : graph.runsOf(d.id)) for (PortRef p : List.of(r.a(), r.b())) if (p.device() == d.id) used.add(p.port());
        int from = type.carriesData() ? 0 : NetDevice.POWER_PORT, to = type.carriesData() ? d.ports() : NetDevice.POWER_PORT + d.powerPorts();
        if (!d.accepts(type)) return OptionalInt.empty();
        for (int i = from; i < to; i++) {
            boolean fits = !type.carriesData() || (type == dev.siliconics.core.CableType.FIBRE ? d.takesFibre(i) : d.takesCopper(i));
            if (!used.contains(i) && fits) return OptionalInt.of(i);
        }
        return OptionalInt.empty();
    }

    /** Adds a run that has already been checked against the world. Returns false and changes nothing if the graph refuses it. */
    public boolean addRun(RunInfo info, PortRef a, PortRef b) {
        long ta = graph.networkId(a.device()), tb = graph.networkId(b.device());
        if (!graph.addRun(new Run(info.id(), a, b, info.type(), info.cells().size(), taps(info)))) return false;
        runs.put(info.id(), info);
        mergeFrom(ta); mergeFrom(tb);
        touched(a.device());
        power.changed();
        setDirty();
        return true;
    }

    /**
     * Cuts a run in two at a block and ends both halves at a joint there. What it joined stays joined through it. The first half
     * keeps the id. Returns false and changes nothing if refused.
     */
    public boolean split(int run, dev.siliconics.core.Cell at, NetDevice joint) {
        RunInfo info = runs.get(run);
        Run old = graph.run(run);
        int index = info == null ? -1 : info.cells().indexOf(at);
        if (index < 0 || old == null) return false;
        attach(joint);
        List<RunInfo.Plug> first = new ArrayList<>(), second = new ArrayList<>();
        first.add(info.plugs().get(0));
        first.add(new RunInfo.Plug(joint.id, at, null));
        second.add(new RunInfo.Plug(joint.id, at, null));
        second.add(info.plugs().get(1));
        for (RunInfo.Plug tap : info.plugs().subList(2, info.plugs().size())) (info.cells().indexOf(tap.cell()) <= index ? first : second).add(tap);
        RunInfo one = new RunInfo(run, info.type(), info.colour(), info.level(), info.cells().subList(0, index + 1), first, info.place());
        RunInfo two = new RunInfo(newRunId(), info.type(), info.colour(), info.level(), info.cells().subList(index, info.cells().size()), second, info.place());
        int port = info.type().carriesData() ? 0 : NetDevice.POWER_PORT;
        graph.removeRun(run);
        if (!graph.addRun(new Run(run, old.a(), new PortRef(joint.id, port), info.type(), one.cells().size(), taps(one)))
                || !graph.addRun(new Run(two.id(), new PortRef(joint.id, port + 1), old.b(), info.type(), two.cells().size(), taps(two)))) {
            graph.removeRun(run);
            graph.addRun(old);
            return false;
        }
        runs.put(run, one);
        runs.put(two.id(), two);
        touched(joint.id);
        power.changed();
        setDirty();
        // The new half first, so that no block is left without a cable in between.
        blocks.refresh(this, two);
        blocks.refresh(this, info);
        return true;
    }
    private static List<Long> taps(RunInfo info) { return info.plugs().stream().skip(2).map(RunInfo.Plug::device).toList(); }

    /** Two networks became one: the jobs of the younger one move to the older one, whose rights now hold for both. */
    private void mergeFrom(long old) {
        if (graph.networkId(old) == old) return;
        moveJobs(old);
        access.remove(old);
    }

    private void moveJobs(long old) {
        long now = graph.networkId(old);
        if (now == old) return;
        JobBoard board = jobs.remove(old);
        if (board == null) return;
        // One from before origins were noted.
        for (Job job : board.jobs()) if (job.origin() == 0) job.origin(computerNear(old));
        jobs.computeIfAbsent(now, k -> new JobBoard()).takeAll(board);
    }

    /** The computer that the orders given at a device belong to: the nearest one that works, or 0. */
    long computerNear(long device) {
        return graph.networkOf(device).stream().map(live::get).filter(d -> d != null && d.compute().operations() > 0)
                .min(Comparator.<NetDevice>comparingInt(d -> graph.path(device, d.id).map(p -> p.hops().size()).orElse(Integer.MAX_VALUE)).thenComparingLong(d -> d.id))
                .map(d -> d.id).orElse(0L);
    }

    /** Whether this part of the world has a machine for what a job still waits for. */
    private boolean works(long device, Job job) {
        Set<ResKey> wanted = job.fromMachines();
        return graph.networkOf(device).stream().map(live::get).anyMatch(d -> d instanceof CraftRunner.Bench && job.needsWorkers()
                || d instanceof CraftRunner.Maker m && !wanted.isEmpty() && m.known().stream().anyMatch(r -> !r.fabricated() && (wanted.contains(r.result().key()) || r.extras().stream().anyMatch(e -> wanted.contains(e.key())))));
    }

    /**
     * Networks came apart. Each job goes on where its computer is, or it would be lost to the base that ordered it. One whose
     * machines are all in the part that it is listed under stays there, as their results come back there. So does one whose
     * computer is left alone, which may be on its way out of a rack.
     */
    private void sendHome(long network) {
        JobBoard board = jobs.get(network);
        if (board == null) return;
        for (Job job : List.copyOf(board.jobs())) {
            if (job.origin() == 0 || graph.device(job.origin()) == null || graph.networkId(job.origin()) == network) continue;
            if (graph.networkOf(job.origin()).size() == 1 || works(network, job) && !works(job.origin(), job)) continue;
            board.remove(job);
            jobs(job.origin()).add(job);
        }
    }

    /**
     * Moves one end of a run from a device to a port of another, as a patch panel does. The cable stays where it lies.
     * Rights and jobs follow the cable, as if it had been cut and laid again. Returns false and changes nothing if refused.
     */
    public boolean repatch(int run, long from, PortRef to) {
        RunInfo info = runs.get(run);
        Run old = graph.run(run);
        if (info == null || old == null || old.a().device() != from && old.b().device() != from) return false;
        boolean first = old.a().device() == from;
        long far = (first ? old.b() : old.a()).device();
        long before = graph.networkId(far);
        Access rights = access.get(before);
        graph.removeRun(run);
        long apart = graph.networkId(far), other = graph.networkId(to.device());
        if (!graph.addRun(new Run(run, first ? to : old.a(), first ? old.b() : to, old.type(), old.length(), old.taps()))) {
            graph.addRun(old);
            return false;
        }
        if (apart != before) {
            if (rights != null) access.putIfAbsent(apart, rights);
            JobBoard board = jobs.remove(before);
            if (board != null) jobs.computeIfAbsent(apart, k -> new JobBoard()).takeAll(board);
        }
        mergeFrom(apart);
        mergeFrom(other);
        sendHome(graph.networkId(far));
        RunInfo next = info.withPlugs(info.plugs().stream().map(p -> p.device() == from ? new RunInfo.Plug(to.device(), p.cell(), p.side()) : p).toList());
        runs.put(run, next);
        touched(from);
        touched(far);
        touched(to.device());
        old.taps().forEach(this::touched);
        power.changed();
        setDirty();
        blocks.refresh(this, next);
        return true;
    }

    public boolean plug(int run, NetDevice d, RunInfo.Plug plug) {
        RunInfo info = runs.get(run);
        long before = graph.networkId(d.id);
        if (info == null || !graph.addTap(run, d.id)) return false;
        List<RunInfo.Plug> plugs = new ArrayList<>(info.plugs());
        plugs.add(plug);
        runs.put(run, info.withPlugs(plugs));
        mergeFrom(before);
        touched(d.id);
        power.changed();
        setDirty();
        return true;
    }

    /** Takes a tap off a run, which stays. */
    public void unplug(int run, long device) {
        RunInfo info = runs.get(run);
        if (info == null) return;
        touched(device);
        long network = graph.networkId(device);
        graph.removeTap(device);
        sendHome(network);
        runs.put(run, info.withPlugs(info.plugs().stream().filter(p -> p.device() != device).toList()));
        touched(device);
        touched(info.plugs().getFirst().device());
        power.changed();
        setDirty();
        blocks.refresh(this, info);
    }

    public void recolour(int run, int colour) {
        RunInfo info = runs.get(run);
        if (info == null) return;
        RunInfo next = info.withColour(colour);
        runs.put(run, next);
        setDirty();
        blocks.refresh(this, next);
    }

    /** Removes a run, its strands in every block, and drops the cable at {@code at} if asked. */
    public @Nullable RunInfo cut(int run, @Nullable ServerLevel level, net.minecraft.core.@Nullable BlockPos at, boolean drop) {
        RunInfo info = runs.remove(run);
        Run joined = graph.run(run);
        if (joined != null) {
            long network = graph.networkId(joined.a().device());
            Access rights = access.get(network);
            for (PortRef p : List.of(joined.a(), joined.b())) touched(p.device());
            joined.taps().forEach(this::touched);
            graph.removeRun(run);
            for (PortRef p : List.of(joined.a(), joined.b())) {
                touched(p.device());
                // Both halves keep the rights they had.
                if (rights != null) access.putIfAbsent(graph.networkId(p.device()), rights);
            }
            joined.taps().forEach(this::touched);
            sendHome(network);
        }
        power.changed();
        setDirty();
        if (info != null) {
            blocks.refresh(this, info);
            if (drop && level != null && at != null) blocks.drop(level, at, info);
        }
        return info;
    }

    /** The cable blocks tell the networks how to show and drop a run, so this package does not depend on them. */
    public interface BlockSide {
        void refresh(Networks networks, RunInfo run);
        void drop(ServerLevel level, net.minecraft.core.BlockPos at, RunInfo run);
        /** The block is in the world and its devices have joined. */
        void arrived(Networks networks, BlockEntity host);
        /** Blocks are about to join. Those that another mod carried here may have been turned round on the way. */
        void arriving(Networks networks, List<BlockEntity> in);
        /** Blocks joined, and some of their devices came from another place: where each of those was. */
        void moved(Networks networks, List<BlockEntity> in, Map<Long, net.minecraft.core.BlockPos> devices);
    }
    public static BlockSide blocks = new BlockSide() {
        @Override public void refresh(Networks networks, RunInfo run) {}
        @Override public void drop(ServerLevel level, net.minecraft.core.BlockPos at, RunInfo run) {}
        @Override public void arrived(Networks networks, BlockEntity host) {}
        @Override public void arriving(Networks networks, List<BlockEntity> in) {}
        @Override public void moved(Networks networks, List<BlockEntity> in, Map<Long, net.minecraft.core.BlockPos> devices) {}
    };

    /** Told of what happens to devices, for what must be known of them while they are not loaded. */
    public interface Watch {
        /** The device has loaded, or it may have gone on or off. */
        default void changed(Networks networks, NetDevice device) {}
        /** The device is gone for good. */
        default void removed(Networks networks, long device) {}
    }
    public static Watch watch = new Watch() {};

    // ------------------------------------------------------------------ rights and jobs
    /** The rights of the network this device is in. They come from its oldest device. */
    public Access access(long device) {
        long id = graph.networkId(device);
        Access a = access.get(id);
        if (a != null) return a;
        Entry e = entries.get(id);
        return Access.ownedBy(e == null ? Access.NOBODY : e.owner);
    }
    public void setAccess(long device, Access rights) {
        access.put(graph.networkId(device), rights);
        // Stores are listed anew, as a card may no longer or now offer one.
        touched(device);
        setDirty();
    }

    /** Checks a right on the server. A device without an owner, such as one placed by a machine, is open to all. */
    public boolean allows(Player player, long device, Right right) {
        if (device == 0) return true;
        Access a = access(device);
        if (Access.NOBODY.equals(a.owner())) return true;
        if (player instanceof ServerPlayer p && p.isCreative() && server.getPlayerList().isOp(p.getGameProfile())) return true;
        var team = player.getTeam();
        return a.allows(player.getUUID(), team == null ? null : team.getName(), right);
    }

    /** For what acts with no player at hand, such as a pipe at a plate: the rights of whoever owns it. */
    public boolean allows(@Nullable UUID player, long device, Right right) {
        if (device == 0) return true;
        Access a = access(device);
        if (Access.NOBODY.equals(a.owner())) return true;
        if (player == null) return false;
        // Teams go by the name of a player, so that things go on in the team's network while whoever placed them is away.
        ServerPlayer here = server.getPlayerList().getPlayer(player);
        var team = here != null ? here.getTeam() : java.util.Optional.ofNullable(server.getProfileCache()).flatMap(c -> c.get(player)).map(p -> server.getScoreboard().getPlayersTeam(p.getName())).orElse(null);
        return a.allows(player, team == null ? null : team.getName(), right);
    }

    /**
     * Whether a device may do this by itself: whoever placed it must be allowed to do it by hand. Else a player who may only
     * rewire could connect a plate of their own and empty the network with it. What nobody placed belongs to the network.
     */
    public boolean ownerAllows(NetDevice d, Right right) {
        Entry e = entries.get(d.id);
        return e == null || Access.NOBODY.equals(e.owner) || allows(e.owner, d.id, right);
    }

    /**
     * Whether a player may join the networks of these devices. The rights of the oldest then hold for all, so whoever may only
     * rewire one of the others would hand it over to somebody who was never let in.
     */
    public boolean mayJoin(Player player, Long... devices) {
        Access kept = access(Stream.of(devices).map(graph::networkId).min(Long::compare).orElse(0L));
        return Stream.of(devices).allMatch(d -> access(d).equals(kept) || allows(player, d, Right.MANAGE));
    }

    public JobBoard jobs(long device) { return jobs.computeIfAbsent(graph.networkId(device), k -> new JobBoard()); }

    // ------------------------------------------------------------------ time
    private void touched(long device) {
        stale.add(device);
        NetDevice d = live.get(device);
        if (d == null || d.network == null || d.network.marked) return;
        d.network.marked = true;
        d.network.devices().forEach(m -> stale.add(m.id));
    }

    private void rebuild() {
        Set<Long> todo = new LinkedHashSet<>(stale);
        stale.clear();
        for (long id : List.copyOf(todo)) {
            Network old = running.remove(id);
            if (old == null) { NetDevice d = live.get(id); old = d == null ? null : d.network; if (old != null) running.remove(old.id); }
            if (old == null) continue;
            old.stop();
            old.devices().forEach(d -> todo.add(d.id));
        }
        for (long id : todo) {
            NetDevice d = live.get(id);
            if (d == null || d.network != null || !d.on()) continue;
            List<NetDevice> members = new ArrayList<>();
            for (long m : graph.networkOf(id)) {
                NetDevice other = live.get(m);
                if (other == null || !other.on()) continue;
                if (other.network != null) { running.remove(other.network.id); other.network.stop(); }
                members.add(other);
            }
            long network = graph.networkId(id);
            Network n = new Network(this, network, graph.version(id), members);
            running.put(network, n);
            n.start();
        }
    }

    public Collection<Network> running() { return running.values(); }

    /** Blocks whose chunk is in memory but no longer runs. They join again once it does. */
    private final Set<BlockEntity> asleep = new LinkedHashSet<>();
    private static final int LOOK_EVERY = 10;

    /**
     * Whether something else than this mod keeps the chunk of a block running. A look at a block keeps its chunk loaded for one
     * more tick, so a network that worked on with nobody near would never let its own chunks go. Such a chunk is only just
     * loaded and does not run, and further out it stays in memory without being saved.
     */
    private static boolean awake(BlockEntity host) {
        if (!(host.getLevel() instanceof ServerLevel level)) return false;
        LevelChunk chunk = level.getChunkSource().getChunkNow(host.getBlockPos().getX() >> 4, host.getBlockPos().getZ() >> 4);
        return chunk != null && chunk.getFullStatus().isOrAfter(FullChunkStatus.BLOCK_TICKING);
    }

    /** Devices leave as their chunk stops, as if it had been unloaded, and come back when it runs again. */
    private void rest() {
        for (NetDevice d : List.copyOf(live.values())) if (!asleep.contains(d.host) && !awake(d.host)) asleep.add(d.host);
        for (BlockEntity host : List.copyOf(asleep)) {
            if (host.isRemoved()) asleep.remove(host);
            else if (awake(host)) {
                asleep.remove(host);
                arrive(host);
            } else leave(host);
        }
    }

    private void tick() {
        long began = System.nanoTime();
        now = server.overworld().getGameTime();
        if (Saves.halted(server)) {
            synchronized (arriving) { arriving.clear(); }
            return;
        }
        List<BlockEntity> in = List.of();
        synchronized (arriving) { if (!arriving.isEmpty()) { in = List.copyOf(new LinkedHashSet<>(arriving)); arriving.clear(); } }
        if (now % LOOK_EVERY == 0) rest();
        if (!in.isEmpty()) join(in);
        if (!stale.isEmpty()) rebuild();
        power.tick(now);
        tickNetworks(now);
        if (!stale.isEmpty()) rebuild();
        storage.tick(now);
        nanos += (System.nanoTime() - began - nanos) / 32;
    }

    private final Set<Long> failed = new java.util.HashSet<>();
    /** The first network that had work last tick and got no time for any of it, or null. */
    private Network passed;

    /**
     * Gives each network its turn. A network may use up to its own limit, and all together up to the limit of the whole mod:
     * each gets an equal part of what is left, so what an idle one leaves goes on to the next, and the first network that
     * got no time for its work this tick starts first in the next. Turns by the clock alone are not fair: behind a row of
     * idle networks the same busy ones would come first tick after tick, and the busy ones after them would never work.
     */
    private void tickNetworks(long now) {
        List<Network> all = new ArrayList<>(running.values());
        long each = (long) (TICK_BUDGET_MS.get() * 1_000_000), left = (long) (TOTAL_BUDGET_MS.get() * 1_000_000);
        int first = passed == null ? -1 : all.indexOf(passed);
        if (first < 0) first = all.isEmpty() ? 0 : (int) Math.floorMod(now, (long) all.size());
        passed = null;
        for (int i = 0; i < all.size(); i++) {
            Network n = all.get(first + i < all.size() ? first + i : first + i - all.size());
            long start = System.nanoTime(), budget = Math.min(each, Math.max(0, left) / (all.size() - i));
            try {
                if (n.tick(now, start + budget) && passed == null) passed = n;
                failed.remove(n.id);
            } catch (RuntimeException | LinkageError e) {
                // Whatever went wrong outside a device, the other networks go on.
                if (failed.add(n.id)) {
                    Siliconics.LOG.error("Network {} stopped ticking after an error", n.id, e);
                    dev.siliconics.api.Fire.networkFaulted(n.id, dev.siliconics.api.SiliconicsEvents.Fault.NETWORK);
                }
            }
            long took = System.nanoTime() - start;
            left -= took;
            n.nanos += (took - n.nanos) / 32;
        }
    }

    private void join(List<BlockEntity> in) {
        Map<Long, GlobalPos> from = new HashMap<>();
        blocks.arriving(this, in);
        for (BlockEntity host : in) if (host instanceof DeviceHost h) h.devices(d -> { Entry e = entries.get(d.id); if (e != null) from.put(d.id, e.pos); });
        for (BlockEntity host : in) attach(host);
        Map<Long, net.minecraft.core.BlockPos> moved = new HashMap<>();
        from.forEach((id, was) -> {
            NetDevice d = live.get(id);
            if (d != null && !was.equals(entries.get(id).pos) && in.contains(d.host)) moved.put(id, was.pos());
        });
        blocks.moved(this, in, moved);
        for (BlockEntity host : in) if (!host.isRemoved()) blocks.arrived(this, host);
    }

    private long nanos;
    /** Average time per tick of a network, in nanoseconds. */
    public long cost(Network n) { return n.nanos; }
    /** Average time per tick of all networks with their power and storage, in nanoseconds. */
    public long cost() { return nanos; }
}
