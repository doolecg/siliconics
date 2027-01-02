package dev.siliconics.quantum;

import com.mojang.serialization.Codec;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.block.Slots;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.computer.DriveBay;
import dev.siliconics.computer.Part;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.quantum.Qpu;
import dev.siliconics.core.quantum.QubitLoans;
import dev.siliconics.core.sim.PartSpec;
import dev.siliconics.core.sim.PartType;
import dev.siliconics.core.sound.Hums;
import dev.siliconics.far.Bridges;
import dev.siliconics.network.Mount;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Storage;
import dev.siliconics.network.Warning;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.Platform;
import dev.siliconics.pocket.Pockets;
import dev.siliconics.pocket.WorldBay;
import dev.siliconics.whole.Glow;
import dev.siliconics.whole.Sweep;
import dev.siliconics.whole.Tunnels;
import dev.siliconics.whole.Wholes;
import dev.siliconics.wifi.Wifi;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import dev.siliconics.mc.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * The core of a quantum computer. It holds one QPU and up to four quantum drives and keeps them cold, and does nothing until a
 * whole {@link Frame} stands round it. It cools only with power and water inside a clean room. The QPU works while all of that
 * holds, the drives are online while it is cold, and once the capacitor has started it, it runs worlds from disks.
 */
public final class Cryostat extends MachineEntity implements MenuProvider, Faces.Energy, WorldlyContainer, Audible, Pockets.Keeper, Slots {
    public static final int QPU = 0, DRIVES = 1, WORLDS = 5, SLOTS = WORLDS + WorldBay.SLOTS;
    private static final double JOIN_GB = 100;
    /** Ticks between two looks at the shell when nothing near it has changed. */
    private static final int LOOK_EVERY = 100;
    /** One bucket. Below this the warning monitor speaks up, and with room for it the network tops the tank up. */
    private static final int BUCKET = 1_000, LOW = BUCKET;
    /** Room temperature in kelvin. */
    public static final double WARM = 295;
    /** After loading, rooms and power sources in other chunks get this many ticks to appear before a fault counts. */
    private static final int GRACE = 40;

    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private final Buffer energy = new Buffer(40_000, this::setChanged);
    private final Link link = new Link();
    private final DriveBay bay = new DriveBay(link);

    private final WorldBay worlds = new WorldBay(this, items.subList(WORLDS, SLOTS), this::setChanged);
    private final QubitLoans<Component> loans = new QubitLoans<>();
    private Frame.@Nullable Whole frame;
    private Frame.@Nullable Fault fault;
    private final Sweep sweep = new Sweep();
    private boolean look = true, started;
    /** Whether it keeps the chunks round it loaded, and whether portable terminals reach it from anywhere. */
    private boolean keeping, remote;
    /** Whether the chunks were asked for or let go since this loaded. */
    private boolean sure;
    private int bridge, total;
    private List<Integer> portBridges = List.of();
    /** Water in the cooling tank, in thousandths of a bucket. */
    private double coolant;

    private double temperature = WARM;
    private boolean cold, powered, clean;
    /** Whether the pump runs, which clients are told for its sound. */
    private boolean pumping;
    /** How much of it is calculating, as a load step that clients are told for its sound. */
    private int calculating;
    /** How many steps of the lamps have come on while it cools down, and 0 at any other time. */
    private int rising;
    /** Ticks for which the lamps of the floor that comes next are lit, and then dark. */
    private static final int BLINK = 10;
    private int offering, age;

    public Cryostat(BlockPos pos, BlockState state) { super(Quantum.CRYOSTAT.get(), pos, state); }

    /** Forge calls this by its name, as in CoreEntity. A whole computer is drawn up through its cooling tower. */
    public AABB getRenderBoundingBox() {
        AABB own = new AABB(getBlockPos());
        return getBlockState().getValue(ShellBlocks.FORMED) ? own.inflate(1, 0, 1).expandTowards(0, 2, 0) : own;
    }

    private final class Link extends PowerFeed implements Pockets.Seat {
        @Override public Pockets.Keeper keeper() { return Cryostat.this; }
        Link() { super(Cryostat.this, "block.siliconics.cryostat", energy, () -> PowerFeed.fe(Quantum.CRYOSTAT_WATTS.get()) * 2); }
        @Override public int ports() { return 1; }
        // The worlds it runs take their memory from the computers of the network.
        @Override public Compute compute() { return offering > 0 || worlds.ramMb() > 0 ? new Compute(0, -worlds.ramMb(), 1, offering) : Compute.NONE; }
        @Override public List<NetDevice> powerLinks() {
            if (frame == null) return List.of();
            List<NetDevice> out = new ArrayList<>();
            for (QuantumPort p : frame.ports()) if (!p.isRemoved()) out.add(p.device());
            if (!frame.capacitor().isRemoved()) out.add(frame.capacitor().cell());
            out.addAll(worlds.sockets());
            return out;
        }
        @Override public List<Mount> mounts() { return networks().storage().mounts(this, 0, 0, key -> true, 0); }
        @Override public void attached() { refit(); }
        @Override public double wants() { return frame != null && holding() ? super.wants() : 0; }
        @Override public boolean open(ServerPlayer player) { return Cryostat.this.open(player); }
        @Override public List<Warning> warnings() {
            if (frame == null) return fault != null && holding() ? List.of(new Warning(false, Text.of("cryostat.no_shell"))) : List.of();
            List<Warning> out = new ArrayList<>(super.warnings());
            if (holding() && coolant < LOW) out.add(new Warning(coolant < 1, Text.of(coolant < 1 ? "quantum.no_coolant" : "quantum.low_coolant")));
            return out;
        }
    }

    // ------------------------------------------------------------------ the quantum computer
    void look() { look = true; }
    public boolean formed() { return frame != null; }
    /** Whether the capacitor has started it and it has run without a break since. */
    @Override public boolean started() { return started; }
    /** What the shell still lacks, or null while it is whole or has not been read yet. */
    public Frame.@Nullable Fault fault() { return fault; }
    @Override public WorldBay worlds() { return worlds; }
    /** What the quantum computer does or waits for. Ask only while the shell is whole. */
    Component state() {
        if (items.get(QPU).isEmpty()) return Text.of("quantum.no_qpu");
        if (started) return Text.of("quantum.running");
        if (!powered) return Text.of("quantum.no_power");
        if (!clean) return Text.of("quantum.not_clean");
        if (coolant < 1) return Text.of("quantum.no_coolant");
        return cold() ? Text.of("quantum.charging", Text.brief(frame.capacitor().energy().stored()), Text.brief(Quantum.START_FE.get())) : Text.of("cryostat.cooling");
    }
    int totalQubits() { return total; }

    // Holders may be in other dimensions, so loans go by the time of the server. The last qubit stays free: without it a loan
    // would cut the links joined to this network and end the search for the cheapest plans.
    private int spare() { return Math.max(0, total - worlds.qubits() - 1); }
    private static long now(ServerLevel level) { return level.getServer().getTickCount(); }
    @Override public boolean lend(Object holder, Component use, int qubits) { return started && level instanceof ServerLevel s && loans.ask(holder, use, qubits, spare(), now(s)); }
    @Override public boolean lendsTo(Object holder) { return loans.holds(holder); }
    @Override public boolean remote() { return remote; }
    void toggleRemote() { remote = !remote; setChanged(); }
    /** The oldest first. */
    List<QubitLoans.Loan<Component>> loans() { return loans.all(); }

    /** Water in the cooling tank, in thousandths of a bucket. */
    public long coolant() { return (long) coolant; }
    /** Takes in water and nothing else. On commit it takes all it is given, as {@link Faces.Intake} asks. */
    long intake(ResKey key, long amount, boolean commit) {
        if (amount <= 0 || Keys.fluid(key) != Fluids.WATER) return 0;
        long n = commit ? amount : Math.min(amount, Math.max(0, Quantum.COOLANT_TANK.get() - (long) Math.ceil(coolant)));
        if (commit) { coolant += n; setChanged(); }
        return n;
    }
    /** Empties one container of water into the tank. Returns what is left of it, or null if it holds something else or does not fit. */
    public @Nullable ItemStack pour(ItemStack container) {
        Platform.Drained held = holdsWater(container);
        if (held == null || held.amount() > Quantum.COOLANT_TANK.get() - coolant) return null;
        coolant += held.amount();
        setChanged();
        level.playSound(null, getBlockPos(), SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1, 1);
        return held.left();
    }
    static Platform.@Nullable Drained holdsWater(ItemStack container) {
        Platform.Drained held = container.isEmpty() ? null : Platform.GET.drain(container.copyWithCount(1));
        return held != null && held.fluid() == Fluids.WATER ? held : null;
    }
    /** Water that is stored on the network keeps the tank full. */
    private void topUp() {
        Network n = link.network();
        if (n == null || Quantum.COOLANT_TANK.get() - coolant < BUCKET) return;
        ResKey key = Keys.in(level.registryAccess()).of(Fluids.WATER, DataComponentPatch.EMPTY);
        if (key != null) coolant += n.extract(null, 0, key, BUCKET, true);
    }
    /** Uses up the coolant for one tick. */
    private boolean cooled() {
        double need = cold() ? Quantum.COOLANT_PER_SECOND.get() / 20 : Quantum.COOLANT_TO_COOL.get() / Quantum.COOL_SECONDS.get() / 20;
        if (coolant < need) { coolant = 0; return false; }
        coolant -= need;
        return true;
    }
    @Nullable Buffer capacitor() { return frame == null ? null : frame.capacitor().energy(); }
    @Override public @Nullable NetDevice hub() { return frame == null ? null : frame.ports().get(0).device(); }

    private void inspect(ServerLevel level) {
        if (link.id() == 0) return;
        Frame.Result now = Frame.check(level, getBlockPos());
        boolean active = frame != null || started || bridge != 0 || !portBridges.isEmpty() || keeping;
        if (now == null) {
            if (active) unform(level);
            return;
        }
        if (now instanceof Frame.Fault f) {
            fault = f;
            if (active) unform(level);
            else Frame.show(level, getBlockPos(), false);
            return;
        }
        Frame.Whole whole = (Frame.Whole) now;
        Networks n = link.networks();
        if (whole.ports().stream().anyMatch(p -> p.device().id() == 0) || whole.capacitor().cell().id() == 0) { look = true; return; }
        fault = null;
        if (!whole.equals(frame)) {
            boolean built = frame == null;
            if (!built) {
                cutFrameBridges(n);
                free(frame);
            }
            frame = whole;
            for (QuantumPort p : whole.ports()) p.core = this;
            whole.capacitor().core(this);
            Frame.show(level, getBlockPos(), true);
            // The lamps that had come on with the cold before this was loaded or changed.
            if (Glow.of(getBlockState()) == Glow.OFF) for (int step = 0; step < rising; step++) Frame.light(level, getBlockPos(), step, Glow.ON);
            chill();
            if (built && age > GRACE) Sounds.play(level, getBlockPos(), Sounds.QUANTUM_LINK);
        }
        // The first port stands for all of them, and everything else is joined to it.
        NetDevice hub = whole.ports().get(0).device();
        if (bridge == 0) { bridge = n.newRunId(); setChanged(); }
        Bridges.join(n, bridge, link, hub, JOIN_GB);
        List<Integer> connected = new ArrayList<>();
        for (QuantumPort p : whole.ports()) {
            if (p.device() == hub) continue;
            if (p.bridge == 0) { p.bridge = n.newRunId(); p.setChanged(); }
            Bridges.join(n, p.bridge, p.device(), hub, JOIN_GB);
            connected.add(p.bridge);
        }
        if (!connected.equals(portBridges)) {
            portBridges = List.copyOf(connected);
            setChanged();
        }
    }

    /** A world or a tunnel it runs goes on while nobody is near, and a portable terminal asks from far away, so the computer, its room and its power have to as well. */
    private void keep(ServerLevel level, boolean on) {
        // What was saved may differ from what the game keeps loaded, after a kill between the two saves.
        if (keeping == on && sure) return;
        sure = true;
        keeping = on;
        setChanged();
        loadAround(level, getBlockPos(), on);
    }

    private static void free(Frame.Whole old) {
        for (QuantumPort p : old.ports()) p.core = null;
        old.capacitor().core(null);
    }

    private void unform(ServerLevel level) {
        Qpu qpu = qpu();
        if (qpu != null && working()) Qpus.write(items.get(QPU), qpu.step(true, false));
        if (link.id() != 0) cutFrameBridges(link.networks());
        if (frame != null) free(frame);
        frame = null;
        started = powered = clean = pumping = false;
        total = offering = calculating = rising = 0;
        loans.clear();
        worlds.stop(level);
        keep(level, false);
        Frame.show(level, getBlockPos(), false);
        glow(level, Glow.OFF);
        chill();
        sync();
    }

    private void cutFrameBridges(Networks n) {
        var main = n.graph().bridge(bridge);
        if (main != null && portBridges.isEmpty()) {
            // Older saves have only the main bridge on the cryostat.
            long hub = main.a() == link.id() ? main.b() : main.a();
            Set<BlockPos> shell = new HashSet<>(Frame.shell(getBlockPos()));
            for (var b : n.graph().snapshot().bridges()) {
                long end = b.a() == hub ? b.b() : b.b() == hub ? b.a() : 0;
                Networks.Entry entry = n.entry(end);
                if (entry != null && entry.kind().equals("block.siliconics.quantum_port")
                        && entry.pos().dimension().equals(level.dimension()) && shell.contains(entry.pos().pos())) Bridges.cut(n, b.id());
            }
        }
        Bridges.cut(n, bridge);
        bridge = 0;
        for (int id : portBridges) Bridges.cut(n, id);
        portBridges = List.of();
    }

    public NetDevice link() { return link; }
    /** Temperature in kelvin. */
    public double temperature() { return temperature; }
    public void temperature(double kelvin) { temperature = Math.max(0, Math.min(WARM, kelvin)); setChanged(); }
    public boolean cold() { return temperature <= Quantum.COLD_KELVIN.get(); }
    /** Qubits offered to the network now. */
    public int qubits() { return offering; }
    public boolean powered() { return powered; }
    public boolean clean() { return clean; }

    @Override public void hum(Audible.Voices out) {
        boolean running = getBlockState().getValue(MachineBlock.LIT);
        // The pump works hard while it cools down and eases once the cold is reached.
        if (pumping) out.add(Sounds.CRYOSTAT_LOOP, running ? 0.3 : 1);
        if (!running) return;
        out.add(Sounds.QUANTUM_LOOP, Sounds.AS_MADE);
        if (calculating > 0) out.add(Sounds.QUBIT_LOOP, Hums.load(calculating));
    }
    @Override protected void saveLook(ValueOutput out) {
        out.putBoolean("pumping", pumping);
        out.putInt("calculating", calculating);
        out.putInt("rising", rising);
    }
    @Override protected void loadLook(ValueInput in) {
        pumping = in.getBooleanOr("pumping", false);
        calculating = in.getIntOr("calculating", 0);
        rising = in.getIntOr("rising", 0);
    }
    /** From 0 to 1, how far it is on its way down to the cold. */
    public float rising() { return (float) rising / Sweep.STEPS; }

    /** Tells clients how much of it calculates: all of it while the network has a job, otherwise the share that worlds and loans take. */
    private void calculate() {
        double load = 0;
        Network n = link.network();
        if (total > 0) {
            int taken = worlds.qubits() + loans.lent();
            if (n != null && !n.jobs().jobs().isEmpty()) load = 1;
            // Even a small loan is heard.
            else if (taken > 0) load = Math.max(0.25, (double) taken / total);
        }
        int step = Hums.step(calculating, load);
        if (step == calculating) return;
        calculating = step;
        sync();
    }

    private boolean holding() { return items.subList(QPU, WORLDS).stream().anyMatch(s -> !s.isEmpty()); }

    /** Takes the energy for one tick of cooling. The capacitor helps out, so that a short break in the supply costs nothing. */
    private boolean draw() {
        long fe = PowerFeed.fe(Quantum.CRYOSTAT_WATTS.get());
        Buffer spare = capacitor();
        return PowerFeed.use(energy.stored() < fe && spare != null && spare.stored() >= fe ? spare : energy, fe);
    }
    private @Nullable Qpu qpu() { return level == null ? null : Qpus.of(level.registryAccess(), items.get(QPU)); }

    @Override public void serverTick(ServerLevel level) {
        if (age <= GRACE) age++;
        if (look || frame != null && !Frame.loaded(level, getBlockPos()) || level.getGameTime() % LOOK_EVERY == 0) {
            look = false;
            inspect(level);
        }
        // Until the whole shell is loaded nothing is known about it, so everything stays as it is.
        if (frame == null && fault == null) return;
        boolean holding = holding();
        // Lamps and the pump still have to go off after the last thing was taken out.
        boolean still = !powered && !pumping && rising == 0 && !sweep.busy() && Glow.of(getBlockState()) == Glow.OFF;
        if (still && !holding && temperature >= WARM && offering == 0) { started = false; total = 0; loans.clear(); worlds.tick(level, false, 0, null, null); keep(level, false); return; }
        powered = frame != null && holding && draw();
        clean = CleanRooms.cleanRoom(level, getBlockPos(), getBlockPos().above()) != null;

        if (powered && level.getGameTime() % 20 == 0) topUp();
        boolean cooling = powered && clean && cooled();
        if (cooling != pumping) { pumping = cooling; sync(); }
        temperature(temperature + (cooling ? -WARM / Quantum.COOL_SECONDS.get() : WARM / Quantum.WARM_SECONDS.get()) / 20);

        boolean held = cooling && cold();
        Qpu qpu = qpu();
        if (qpu != null && (held || age > GRACE)) {
            Qpu next = qpu.step(!held && working(), held);
            if (next != qpu) Qpus.write(items.get(QPU), next);
            qpu = next;
        }
        boolean chilled = cold();
        // After a restart its room may not be there yet, which is no reason to start again.
        if (age > GRACE) started &= held && qpu != null;
        boolean lit = false;
        if (!started && held && qpu != null && PowerFeed.enough(frame.capacitor().energy(), Quantum.START_FE.get())) {
            started = lit = true;
            Sounds.play(level, getBlockPos(), Sounds.POWER_ON);
        }
        total = held && qpu != null ? qpu.qubits() * (started ? Quantum.FACTOR.get() : 1) : 0;
        double memory = worlds.ramMb();
        worlds.tick(level, started, total, capacitor(), link.network());
        keep(level, worlds.busy() && Pockets.KEEP_LOADED.get() || remote && started && Wifi.REMOTE_KEEP_LOADED.get()
                || Wholes.TUNNEL_LOADS.get() && loans.all().stream().anyMatch(l -> l.holder() instanceof Tunnels.Loan));
        if (total == 0) loans.clear();
        loans.settle(spare(), now(level));
        int now = total - worlds.qubits() - loans.lent();
        if (chilled != cold) {
            // Losing the cold takes the drives offline and damages a busy QPU.
            if (!chilled && holding && age > GRACE) Sounds.play(level, getBlockPos(), Sounds.ALERT);
            cold = chilled;
            chill();
        }
        if (now != offering || worlds.ramMb() != memory) {
            offering = now;
            link.changed();
        }
        glow(level, held ? coolant < LOW ? Glow.LOW : Glow.ON : frame != null && holding && !cooling && (powered || age > GRACE) ? Glow.FAULT : Glow.OFF);
        rise(level, cooling && !held ? 1 + Sweep.step((WARM - temperature) / (WARM - Quantum.COLD_KELVIN.get())) : 0, held);
        if (lit && age > GRACE) {
            // All goes dark for a moment, and then the light runs up the whole shell.
            for (int step = 0; step < Sweep.STEPS; step++) Frame.light(level, getBlockPos(), step, Glow.OFF);
            sweep.start(Glow.of(getBlockState()));
        }
        sweep.tick(step -> { if (frame != null) Frame.light(level, getBlockPos(), step, Glow.of(getBlockState())); });
        if (level.getGameTime() % 20 == 0) calculate();
    }

    /** Shows how it is. The cryostat changes at once, and the shell round it follows from the floor up. */
    private void glow(ServerLevel level, Glow next) {
        if (Glow.of(getBlockState()) == next) return;
        level.setBlock(getBlockPos(), next.on(getBlockState()), 3);
        BlockState upper = level.getBlockState(getBlockPos().above());
        if (upper.is(Quantum.CRYOSTAT_BLOCK.get())) level.setBlock(getBlockPos().above(), next.on(upper), 2);
        if (frame != null) sweep.start(next);
    }

    /** Lets the lamps climb with the cold, floor by floor, while those of the next floor blink. */
    private void rise(ServerLevel level, int reach, boolean held) {
        if (frame == null || sweep.busy() || reach == 0 && rising == 0) return;
        if (reach < rising) {
            rising = 0;
            // Whatever is wrong has its own lamps already. Without that they go out from the top.
            if (!held && Glow.of(getBlockState()) == Glow.OFF) sweep.start(Glow.OFF);
            sync();
            return;
        }
        if (reach > rising) {
            Frame.light(level, getBlockPos(), rising++, Glow.ON);
            sync();
        } else if (level.getGameTime() % BLINK == 0) Frame.light(level, getBlockPos(), Frame.next(rising), level.getGameTime() / BLINK % 2 == 0 ? Glow.ON : Glow.OFF);
    }

    /** Whether a fault now would damage the QPU. */
    private boolean working() { return (offering > 0 || worlds.qubits() > 0 || loans.lent() > 0) && busy(); }
    /** Whether the QPU is running a job, joining two networks or lent out. */
    private boolean busy() {
        if (worlds.qubits() > 0 || loans.lent() > 0) return true;
        Network n = link.network();
        if (n == null) return false;
        if (!n.jobs().jobs().isEmpty()) return true;
        var members = n.members();
        Set<Integer> own = new HashSet<>(Set.of(bridge));
        if (frame != null) for (QuantumPort p : frame.ports()) own.add(p.bridge);
        return link.networks().graph().snapshot().bridges().stream().anyMatch(b -> b.gb() > 0 && !own.contains(b.id()) && (members.contains(b.a()) || members.contains(b.b())));
    }

    private void chill() {
        if (link.id() == 0) return;
        link.networks().storage().vault().setCold(Storage.host(link), cold && frame != null);
        link.networks().storage().setDirty();
        link.changed();
    }

    private List<ItemStack> drives() { return items.subList(DRIVES, WORLDS); }

    private void refit() {
        if (link.id() == 0) return;
        cold = cold();
        bay.refresh(drives());
        // A drive that has just been mounted starts warm.
        chill();
    }

    /** Brings the tooltips of the drives up to date. */
    void label() { if (link.id() != 0) bay.label(drives()); }

    @Override protected void breaking(ServerLevel level) {
        keep(level, false);
        if (frame != null || bridge != 0 || !portBridges.isEmpty()) unform(level);
        bay.release(drives());
    }
    @Override protected void broken(ServerLevel level, BlockPos pos) { Containers.dropContents(level, pos, this); }

    @Override protected NetDevice device() { return link; }
    @Override public EnergyPort energyAt(@Nullable Direction side) { return energy.intake(); }

    @Override protected void save(ValueOutput out) {
        ContainerHelper.saveAllItems(out.tag(), items, true);
        energy.save(out);
        out.putDouble("temperature", temperature);
        out.putBoolean("started", started);
        out.putDouble("coolant", coolant);
        out.putBoolean("keeping", keeping);
        out.putBoolean("remote", remote);
        out.putInt("bridge", bridge);
        out.store("port_bridges", Codec.INT.listOf(), portBridges);
        worlds.save(out);
    }
    @Override protected void load(ValueInput in) {
        items.clear();
        ContainerHelper.loadAllItems(in.tag(), items);
        energy.load(in);
        temperature = in.getDoubleOr("temperature", WARM);
        started = in.getBooleanOr("started", false);
        coolant = Math.max(0, in.getDoubleOr("coolant", 0));
        keeping = in.getBooleanOr("keeping", false);
        remote = in.getBooleanOr("remote", false);
        bridge = in.getIntOr("bridge", 0);
        portBridges = in.read("port_bridges", Codec.INT.listOf()).orElse(List.of());
        worlds.load(in);
        cold = cold();
    }

    // ------------------------------------------------------------------ container
    private void changedContents() {
        setChanged();
        refit();
    }

    @Override public ItemStack removeItem(int slot, int count) {
        label();
        ItemStack out = ContainerHelper.removeItem(items, slot, count);
        if (!out.isEmpty()) changedContents();
        return out;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { label(); return ContainerHelper.takeItem(items, slot); }
    @Override public void setItem(int slot, ItemStack stack) { items.set(slot, stack); changedContents(); }
    @Override public int getMaxStackSize() { return 1; }
    @Override public NonNullList<ItemStack> slots() { return items; }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return level != null && fits(level.registryAccess(), slot, stack); }
    /** What each slot takes, also for the client, which has no container behind its slots. */
    static boolean fits(HolderLookup.Provider registries, int slot, ItemStack stack) {
        if (slot == QPU) return stack.is(Quantum.QPU.get());
        if (slot >= WORLDS) return stack.is(Pockets.DISK.get());
        PartSpec part = Part.of(registries, stack);
        return part != null && part.type() == PartType.DRIVE && part.stat("cold") > 0;
    }
    @Override public void clearContent() { items.clear(); changedContents(); }
    // Parts go in and out by hand only, so that a hopper cannot take them past the rights of the network.
    @Override public int[] getSlotsForFace(Direction side) { return new int[0]; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) { return false; }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return false; }

    @Override public Component getDisplayName() { return frame != null && link.customName().isEmpty() ? Text.of("quantum.light") : link.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return frame != null ? new QuantumMenu(id, inventory, this) : new CryostatMenu(id, inventory, this);
    }
}
