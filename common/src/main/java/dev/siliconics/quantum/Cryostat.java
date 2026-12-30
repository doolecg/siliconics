package dev.siliconics.quantum;

import com.mojang.serialization.Codec;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.Slots;
import dev.siliconics.block.Ticks;
import dev.siliconics.computer.DriveBay;
import dev.siliconics.computer.Part;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.quantum.Qpu;
import dev.siliconics.core.quantum.QubitLoans;
import dev.siliconics.core.sim.PartSpec;
import dev.siliconics.core.sim.PartType;
import dev.siliconics.core.sound.Hums;
import dev.siliconics.far.Bridges;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ContainerHelper;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.Fluids;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.SoundEvents;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.mc.WorldlyContainer;
import dev.siliconics.network.Mount;
import dev.siliconics.whole.Glow;
import dev.siliconics.whole.Sweep;
import dev.siliconics.whole.Tunnels;
import dev.siliconics.whole.Wholes;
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
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import dev.siliconics.wifi.Wifi;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/**
 * The core of a quantum computer. It holds one QPU and up to four quantum drives and keeps them cold, and does nothing until a
 * whole {@link Frame} stands round it. It cools only with power and water inside a clean room. The QPU works while all of that
 * holds, the drives are online while it is cold, and once the capacitor has started it, it runs worlds from disks.
 */
public final class Cryostat extends MachineEntity implements Ticks, MenuProvider, Faces.Energy, WorldlyContainer, Audible, Pockets.Keeper, Slots {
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
    private final Buffer energy = new Buffer(40_000, this::markDirty);
    private final Link link = new Link();
    private final DriveBay bay = new DriveBay(link);

    private final WorldBay worlds = new WorldBay(this, items.subList(WORLDS, SLOTS), this::markDirty);
    private final QubitLoans<Component> loans = new QubitLoans<>();
    private Frame.@Nullable Whole frame;
    private Frame.@Nullable Fault fault;
    private final Sweep sweep = new Sweep();
    private boolean look = true, started;
    /** Whether it keeps the chunks round it loaded, and whether portable terminals reach it from anywhere. */
    private boolean keeping, remote;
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

    /** For the game, which makes one this way when it reads a chunk. */
    public Cryostat() { this(BlockPos.ORIGIN, null); }
    public Cryostat(BlockPos pos, @Nullable IBlockState state) { super(Quantum.CRYOSTAT.get(), pos, state); }

    private final class Link extends PowerFeed implements Pockets.Seat {
        @Override public Pockets.Keeper keeper() { return Cryostat.this; }
        Link() { super(Cryostat.this, "block.siliconics.cryostat", energy, () -> PowerFeed.fe(Quantum.CRYOSTAT_WATTS.get()) * 2); }
        @Override public int ports() { return 1; }
        // The worlds it runs take their memory from the computers of the network.
        @Override public Compute compute() { return offering > 0 || worlds.ramMb() > 0 ? new Compute(0, -worlds.ramMb(), 1, offering) : Compute.NONE; }
        @Override public List<NetDevice> powerLinks() {
            if (frame == null) return List.of();
            List<NetDevice> out = new ArrayList<>();
            for (QuantumPort p : frame.ports()) if (!p.isInvalid()) out.add(p.device());
            if (!frame.capacitor().isInvalid()) out.add(frame.capacitor().cell());
            out.addAll(worlds.sockets());
            return out;
        }
        @Override public List<Mount> mounts() { return networks().storage().mounts(this, 0, 0, key -> true, 0); }
        @Override public void attached() { refit(); }
        @Override public double wants() { return frame != null && holding() ? super.wants() : 0; }
        @Override public boolean open(EntityPlayerMP player) { return Cryostat.this.open(player); }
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
    private static long now(WorldServer level) { return level.getMinecraftServer().getTickCounter(); }
    @Override public boolean lend(Object holder, Component use, int qubits) { return started && world instanceof WorldServer s && loans.ask(holder, use, qubits, spare(), now(s)); }
    @Override public boolean lendsTo(Object holder) { return loans.holds(holder); }
    @Override public boolean remote() { return remote; }
    void toggleRemote() { remote = !remote; markDirty(); }
    /** The oldest first. */
    List<QubitLoans.Loan<Component>> loans() { return loans.all(); }

    /** Water in the cooling tank, in thousandths of a bucket. */
    public long coolant() { return (long) coolant; }
    /** Takes in water and nothing else. On commit it takes all it is given, as {@link Faces.Intake} asks. */
    long intake(ResKey key, long amount, boolean commit) {
        if (amount <= 0 || Keys.fluid(key) != Fluids.WATER) return 0;
        long n = commit ? amount : Math.min(amount, Math.max(0, Quantum.COOLANT_TANK.get() - (long) Math.ceil(coolant)));
        if (commit) { coolant += n; markDirty(); }
        return n;
    }
    /** Empties one container of water into the tank. Returns what is left of it, or null if it holds something else or does not fit. */
    public @Nullable ItemStack pour(ItemStack container) {
        Platform.Drained held = holdsWater(container);
        if (held == null || held.amount() > Quantum.COOLANT_TANK.get() - coolant) return null;
        coolant += held.amount();
        markDirty();
        Levels.playSound(world, null, getPos(), SoundEvents.BUCKET_EMPTY, SoundCategory.BLOCKS, 1, 1);
        return held.left();
    }
    static Platform.@Nullable Drained holdsWater(ItemStack container) {
        Platform.Drained held = container.isEmpty() ? null : Platform.GET.drain(Stacks.copyWithCount(container, 1));
        return held != null && held.fluid() == Fluids.WATER ? held : null;
    }
    /** Water that is stored on the network keeps the tank full. */
    private void topUp() {
        Network n = link.network();
        if (n == null || Quantum.COOLANT_TANK.get() - coolant < BUCKET) return;
        ResKey key = Keys.in(Levels.registryAccess(world)).of(Fluids.WATER, DataComponentPatch.EMPTY);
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
    @Override public @Nullable NetDevice hub() { return frame == null ? null : frame.ports().getFirst().device(); }

    private void inspect(WorldServer level) {
        if (link.id() == 0) return;
        Frame.Result now = Frame.check(level, getPos());
        boolean active = frame != null || started || bridge != 0 || !portBridges.isEmpty() || keeping;
        if (now == null) {
            if (active) unform(level);
            return;
        }
        if (now instanceof Frame.Fault f) {
            fault = f;
            if (active) unform(level);
            else Frame.show(level, getPos(), false);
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
            Frame.show(level, getPos(), true);
            chill();
            if (built && age > GRACE) Sounds.play(level, getPos(), Sounds.QUANTUM_LINK);
        }
        // The first port stands for all of them, and everything else is joined to it.
        NetDevice hub = whole.ports().getFirst().device();
        if (bridge == 0) { bridge = n.newRunId(); markDirty(); }
        Bridges.join(n, bridge, link, hub, JOIN_GB);
        List<Integer> connected = new ArrayList<>();
        for (QuantumPort p : whole.ports()) {
            if (p.device() == hub) continue;
            if (p.bridge == 0) { p.bridge = n.newRunId(); p.markDirty(); }
            Bridges.join(n, p.bridge, p.device(), hub, JOIN_GB);
            connected.add(p.bridge);
        }
        if (!connected.equals(portBridges)) {
            portBridges = List.copyOf(connected);
            markDirty();
        }
    }

    /** A world or a tunnel it runs goes on while nobody is near, and a portable terminal asks from far away, so the computer, its room and its power have to as well. */
    private void keep(WorldServer level, boolean on) {
        if (keeping == on) return;
        keeping = on;
        markDirty();
        loadAround(level, getPos(), on);
    }

    private static void free(Frame.Whole old) {
        for (QuantumPort p : old.ports()) p.core = null;
        old.capacitor().core(null);
    }

    private void unform(WorldServer level) {
        Qpu qpu = qpu();
        if (qpu != null && working()) Qpus.write(items.get(QPU), qpu.step(true, false));
        if (link.id() != 0) cutFrameBridges(link.networks());
        if (frame != null) free(frame);
        frame = null;
        started = powered = clean = pumping = false;
        total = offering = calculating = 0;
        loans.clear();
        worlds.stop(level);
        keep(level, false);
        Frame.show(level, getPos(), false);
        glow(level, Glow.OFF);
        chill();
        sync();
    }

    private void cutFrameBridges(Networks n) {
        var main = n.graph().bridge(bridge);
        if (main != null && portBridges.isEmpty()) {
            // Older saves have only the main bridge on the cryostat.
            long hub = main.a() == link.id() ? main.b() : main.a();
            Set<BlockPos> shell = new HashSet<>(Frame.shell(getPos()));
            for (var b : n.graph().snapshot().bridges()) {
                long end = b.a() == hub ? b.b() : b.b() == hub ? b.a() : 0;
                Networks.Entry entry = n.entry(end);
                if (entry != null && entry.kind().equals("block.siliconics.quantum_port")
                        && entry.pos().dimension().equals(Levels.dimension(world)) && shell.contains(entry.pos().pos())) Bridges.cut(n, b.id());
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
    public void temperature(double kelvin) { temperature = Math.max(0, Math.min(WARM, kelvin)); markDirty(); }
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
    private @Nullable Qpu qpu() { return world == null ? null : Qpus.of(Levels.registryAccess(world), items.get(QPU)); }

    @Override public boolean gone() { return isInvalid(); }
    @Override public void serverTick(WorldServer level) {
        if (age <= GRACE) age++;
        if (look || frame != null && !Frame.loaded(level, getPos()) || level.getTotalWorldTime() % LOOK_EVERY == 0) {
            look = false;
            inspect(level);
        }
        // Until the whole shell is loaded nothing is known about it, so everything stays as it is.
        if (frame == null && fault == null) return;
        boolean holding = holding();
        if (!holding && temperature >= WARM && offering == 0) { started = false; total = 0; loans.clear(); worlds.tick(level, false, 0, null, null); keep(level, false); return; }
        powered = frame != null && holding && draw();
        clean = CleanRooms.cleanRoom(level, getPos(), getPos().up()) != null;

        if (powered && level.getTotalWorldTime() % 20 == 0) topUp();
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
            Sounds.play(level, getPos(), Sounds.POWER_ON);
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
            if (!chilled && holding && age > GRACE) Sounds.play(level, getPos(), Sounds.ALERT);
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
            for (int step = 0; step < Sweep.STEPS; step++) Frame.light(level, getPos(), step, Glow.OFF);
            sweep.start(Glow.of(getBlockState()));
        }
        sweep.tick(step -> { if (frame != null) Frame.light(level, getPos(), step, Glow.of(getBlockState())); });
        if (level.getTotalWorldTime() % 20 == 0) calculate();
    }

    /** Shows how it is. The cryostat changes at once, and the shell round it follows from the floor up. */
    private void glow(WorldServer level, Glow next) {
        if (Glow.of(getBlockState()) == next) return;
        States.set(level, getPos(), next.on(getBlockState()), 3);
        IBlockState upper = level.getBlockState(getPos().up());
        if (States.is(upper, Quantum.CRYOSTAT_BLOCK.get())) level.setBlockState(getPos().up(), upper.withProperty(MachineBlock.LIT, next.runs), 2);
        if (frame != null) sweep.start(next);
    }

    /** Lets the lamps climb with the cold, floor by floor, while those of the next floor blink. */
    private void rise(WorldServer level, int reach, boolean held) {
        if (frame == null || sweep.busy() || reach == 0 && rising == 0) return;
        if (reach < rising) {
            rising = 0;
            // Whatever is wrong has its own lamps already. Without that they go out from the top.
            if (!held && Glow.of(getBlockState()) == Glow.OFF) sweep.start(Glow.OFF);
            sync();
            return;
        }
        if (reach > rising) {
            Frame.light(level, getPos(), rising++, Glow.ON);
            sync();
        } else if (level.getTotalWorldTime() % BLINK == 0) Frame.light(level, getPos(), Frame.next(rising), level.getTotalWorldTime() / BLINK % 2 == 0 ? Glow.ON : Glow.OFF);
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

    @Override protected void breaking(WorldServer level) {
        keep(level, false);
        if (frame != null || bridge != 0 || !portBridges.isEmpty()) unform(level);
        bay.release(drives());
    }
    @Override protected void broken(WorldServer level, BlockPos pos) { Containers.dropContents(level, pos, this); }

    @Override protected NetDevice device() { return link; }
    @Override public EnergyPort energyAt(@Nullable EnumFacing side) { return energy.intake(); }

    @Override protected void save(ValueOutput out) {
        ContainerHelper.saveAllItems(out.tag(), items, true, out.registries());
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
        ContainerHelper.loadAllItems(in.tag(), items, in.registries());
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
        markDirty();
        refit();
    }

    @Override public ItemStack decrStackSize(int slot, int count) {
        label();
        ItemStack out = ContainerHelper.removeItem(items, slot, count);
        if (!out.isEmpty()) changedContents();
        return out;
    }
    @Override public ItemStack removeStackFromSlot(int slot) { label(); return ContainerHelper.takeItem(items, slot); }
    @Override public void setInventorySlotContents(int slot, ItemStack stack) { items.set(slot, stack); changedContents(); }
    @Override public int getInventoryStackLimit() { return 1; }
    @Override public NonNullList<ItemStack> slots() { return items; }
    @Override public boolean isUsableByPlayer(EntityPlayer player) { return Containers.stillValidBlockEntity(this, player); }
    @Override public boolean isItemValidForSlot(int slot, ItemStack stack) {
        if (slot == QPU) return Stacks.is(stack, Quantum.QPU.get());
        if (slot >= WORLDS) return Stacks.is(stack, Pockets.DISK.get());
        PartSpec part = world == null ? null : Part.of(Levels.registryAccess(world), stack);
        return part != null && part.type() == PartType.DRIVE && part.stat("cold") > 0;
    }
    @Override public void clear() { items.clear(); changedContents(); }
    // Parts go in and out by hand only, so that a hopper cannot take them past the rights of the network.
    @Override public int[] getSlotsForFace(EnumFacing side) { return new int[0]; }
    @Override public boolean canInsertItem(int slot, ItemStack stack, @Nullable EnumFacing side) { return false; }
    @Override public boolean canExtractItem(int slot, ItemStack stack, EnumFacing side) { return false; }

    @Override public Component title() { return frame != null && link.customName().isEmpty() ? Text.of("quantum.light") : link.name(); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) {
        return frame != null ? new QuantumMenu(id, inventory, this) : new CryostatMenu(id, inventory, this);
    }
}
