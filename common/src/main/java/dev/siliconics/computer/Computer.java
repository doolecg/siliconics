package dev.siliconics.computer;

import dev.siliconics.Config;
import dev.siliconics.Text;
import dev.siliconics.automation.Crontab;
import dev.siliconics.block.Slots;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.net.Role;
import dev.siliconics.core.os.OsDisk;
import dev.siliconics.core.os.OsDisks;
import dev.siliconics.core.sound.Hums;
import dev.siliconics.core.storage.Wear;
import dev.siliconics.sound.Sounds;
import dev.siliconics.core.sim.Capacity;
import dev.siliconics.core.sim.Demand;
import dev.siliconics.core.sim.Advice;
import dev.siliconics.core.sim.Diagnose;
import dev.siliconics.core.sim.Heat;
import dev.siliconics.core.sim.MachineStats;
import dev.siliconics.core.sim.PartSpec;
import dev.siliconics.core.sim.PartType;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.nas.Notices;
import dev.siliconics.network.Owned;
import dev.siliconics.network.Mount;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Storage;
import dev.siliconics.network.Warning;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import org.jspecify.annotations.Nullable;

/** A computer built from parts. A tower case holds one, and a rack holds one for each server in it. */
public class Computer extends NetDevice implements Slots {
    /** Slots: board, CPU, cooler, power supply, 4 RAM, 3 PCIe, 2 M.2, 4 SATA and the OS drive. */
    public static final int BOARD = 0, CPU = 1, COOLER = 2, PSU = 3, RAM = 4, PCIE = 8, M2 = 11, SATA = 13, OS = 17, SLOTS = 18;
    private static final int SECOND = 20;

    public static final Config.Option<Double> IDLE_DRAW = Config.number("power.computerIdleShare", 0.4, 0, 1, "Part of its full power that a computer draws when it has nothing to do.");
    public static final Config.Option<Double> CASE_COOLING = Config.number("computer.caseCoolingWatts", 40.0, 0, 100_000, "Heat a case gives off without a cooler, in watts.");
    public static final Config.Option<Double> ROOM = Config.number("computer.roomCelsius", 21.0, -100, 80, "Temperature of a computer that is off.");

    private final Runnable look;
    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private final DriveBay bay = new DriveBay(this);
    private final Crontab tasks = new Crontab(this);
    private MachineStats stats = MachineStats.of(List.of());
    private boolean switched = true, running;
    private int priority, take;
    private double celsius = 21, watts, load;
    private long lastWork;
    private int hum, broken = -1;
    private boolean spinning;
    /** Whether the block has shown how this is since it loaded. It may have been saved while it ran, and have no power now. */
    private boolean looked, loading;
    /** What was in the slots that cannot be changed while the computer runs, at the last look. Null until the first. */
    private Item @Nullable [] seated;
    /** The kind of slot whose part was pulled out of the running computer, or empty. */
    private String pulled = "";
    /** The OS drive that was last fitted, so that loading the world does not count as fitting it. */
    private @Nullable UUID disk;

    /** @param look called on the server when the computer turns on or off, or should sound different */
    public Computer(BlockEntity host, int slot, Runnable look) { super(host, slot); this.look = look; }

    // ------------------------------------------------------------------ parts
    /** How many slots of a group the board offers, for the group that starts at {@code first}. */
    public static int open(@Nullable PartSpec board, int first) {
        if (first == BOARD) return 1;
        if (board == null || board.type() != PartType.BOARD) return 0;
        return switch (first) {
            case CPU -> Math.min(1, board.slots(PartType.CPU));
            case COOLER -> Math.min(1, board.slots(PartType.COOLER));
            case PSU -> Math.min(1, board.slots(PartType.PSU));
            case RAM -> Math.min(4, board.slots(PartType.RAM));
            case PCIE -> Math.min(3, Math.max(board.slots(PartType.GPU), Math.max(board.slots(PartType.NIC), board.slots(PartType.RADIO))));
            case M2 -> Math.min(2, board.m2Slots());
            case SATA -> Math.min(4, board.slots(PartType.DRIVE));
            case OS -> 1;
            default -> 0;
        };
    }
    /** Whether this kind of drive fits the OS slot. */
    static boolean canBeOs(PartSpec drive) { return drive.stat("cold") == 0 && drive.source() == null && !drive.m2(); }
    public static int group(int slot) { return slot >= OS ? OS : slot >= SATA ? SATA : slot >= M2 ? M2 : slot >= PCIE ? PCIE : slot >= RAM ? RAM : slot; }

    /** Whether a part may go in a slot. The board decides how many there are and how new the parts may be. */
    public static boolean fits(int slot, PartSpec part, @Nullable PartSpec board) {
        int group = group(slot);
        boolean right = switch (part.type()) {
            case BOARD -> group == BOARD;
            case CPU -> group == CPU;
            case COOLER -> group == COOLER;
            case PSU -> group == PSU;
            case RAM -> group == RAM;
            case GPU, NIC, RADIO -> group == PCIE;
            case DRIVE -> group == OS ? canBeOs(part) : part.stat("cold") == 0 && group == (part.m2() ? M2 : SATA);
            case QPU -> false;
        };
        return right && (group == BOARD || board != null && part.tier() <= board.tier() && slot - group < open(board, group));
    }

    /** The same for a certain item: a drive holds either things or an operating system. */
    public static boolean accepts(int slot, ItemStack stack, PartSpec part, @Nullable PartSpec board) {
        return fits(slot, part, board) && (slot == OS ? OsLabel.refusal(stack) == null : !OsLabel.on(stack));
    }

    private @Nullable PartSpec spec(int slot) { return host.getLevel() == null ? null : Part.of(host.getLevel().registryAccess(), items.get(slot)); }
    public @Nullable PartSpec board() { return spec(BOARD); }
    /** The fitted parts of one type. */
    public List<PartSpec> parts(PartType type) {
        List<PartSpec> out = new ArrayList<>();
        for (int i = 0; i < SLOTS; i++) { PartSpec p = spec(i); if (p != null && p.type() == type) out.add(p); }
        return out;
    }
    /** The drives that store things. The OS drive is not one of them. */
    private List<ItemStack> drives() { return items.subList(M2, OS); }
    public List<ItemStack> contents() { return items; }
    public void fill(List<ItemStack> parts) {
        for (int i = 0; i < SLOTS; i++) items.set(i, i < parts.size() ? parts.get(i).copy() : ItemStack.EMPTY);
    }

    private List<Boolean> shown = List.of();
    /** Which drive slots hold a drive, M.2 first. */
    public List<Boolean> filled() { return drives().stream().map(s -> !s.isEmpty()).toList(); }

    /** Shuts the computer down if a part was pulled out of it while it ran. SATA drives are made to be swapped. */
    private void seat() {
        Item[] now = new Item[SATA];
        for (int i = 0; i < SATA; i++) now[i] = items.get(i).getItem();
        Item[] before = seated;
        seated = now;
        if (before == null || !running) return;
        for (int i = 0; i < SATA; i++) {
            if (before[i] == Items.AIR || before[i] == now[i]) continue;
            switched = false;
            dropSignals(tasks.disk());
            pulled = switch (group(i)) { case BOARD -> "board"; case CPU -> "cpu"; case COOLER -> "cooler"; case PSU -> "psu"; case RAM -> "ram"; case PCIE -> "pcie"; default -> "m2"; };
            Sounds.play(level(), pos(), Sounds.ALERT);
            return;
        }
    }

    // ------------------------------------------------------------------ the OS drive
    private OsDrives osDrives() { return OsDrives.of(level().getServer()); }
    /** What is on the OS drive, or null without one. */
    public @Nullable OsDisk os() { return id() == 0 ? null : osDrives().disks().at(id()); }
    /** The address of the OS drive, or empty without one. */
    public String address() { OsDisk d = os(); return d == null ? "" : OsDisks.address(d.number()); }

    /** Brings the disk in step with the drive in the slot. A copy of a drive that is in use elsewhere does nothing. */
    private void mountOs() {
        OsDrives all = osDrives();
        ItemStack stack = items.get(OS);
        OsDisk now = null;
        if (!stack.isEmpty()) {
            UUID id = OsLabel.id(stack);
            now = all.disks().create(id == null ? UUID.randomUUID() : id, networks()::newNumber);
            UUID wanted = now.id();
            if (!all.disks().mount(id(), wanted, other -> holds(other, wanted))) now = null;
            else label(stack, now);
        }
        if (now == null) all.disks().unmount(id());
        UUID id = now == null ? null : now.id();
        if (tasks.disk() != now) dropSignals(tasks.disk());
        if (now != null && tasks.disk() != now) tasks.insert(now, running && !id.equals(disk));
        if (now == null && tasks.disk() != null) tasks.eject();
        if (!Objects.equals(id, disk)) host.setChanged();
        disk = id;
        all.setDirty();
    }

    /** Signals wait for a computer that is out of sight or has lost its power, but not for one that a player stopped. */
    private void dropSignals(@Nullable OsDisk from) {
        if (from == null || from.mail().waiting().isEmpty()) return;
        from.mail().waiting().clear();
        osDrives().setDirty();
    }

    /** Whether another device still has this OS drive. One that is not loaded is taken at its word. */
    private boolean holds(long other, UUID os) {
        if (networks().entry(other) == null) return false;
        NetDevice d = networks().device(other);
        return d == null || d instanceof Computer c && os.equals(OsLabel.id(c.items.get(OS)));
    }

    private static void label(ItemStack stack, OsDisk disk) {
        OsLabel l = OsLabel.of(disk);
        if (!l.equals(stack.get(Hardware.OS_LABEL.get()))) stack.set(Hardware.OS_LABEL.get(), l);
    }

    /** Brings the tooltips of all drives up to date. */
    public void label() {
        bay.label(drives());
        OsDisk d = os();
        if (d != null) label(items.get(OS), d);
    }

    /** Deletes what is on the OS drive and takes it out, as the drive it was before. */
    public ItemStack erase() {
        OsDisk d = os();
        if (d == null) return ItemStack.EMPTY;
        ItemStack out = items.get(OS).copy();
        out.remove(Hardware.OS_LABEL.get());
        osDrives().disks().remove(d.id());
        items.set(OS, ItemStack.EMPTY);
        setChanged();
        return out;
    }

    /** The computer is going. Its drives can be fitted elsewhere. Call before the device is removed from the network. */
    public void release() {
        dropSignals(os());
        label();
        bay.release(drives());
        osDrives().disks().unmount(id());
        osDrives().setDirty();
    }

    /** Before OS drives, a computer kept its jobs itself. They get a drive for free, even without a board, so that none are lost. */
    private void moveOldJobs() {
        if (!items.get(OS).isEmpty()) return;
        List<String> old = tasks.takeOld();
        if (old.isEmpty()) return;
        OsDisk d = osDrives().disks().create(UUID.randomUUID(), networks()::newNumber);
        for (int i = 0; i < Math.min(old.size(), OsDisk.JOBS); i++) d.job(i, old.get(i));
        ItemStack stack = new ItemStack(Hardware.part("hdd"));
        label(stack, d);
        items.set(OS, stack);
        disk = d.id();
        host.setChanged();
    }

    private void refit() {
        if (id() == 0) return;
        seat();
        mountOs();
        int ports = ports();
        simulationChanged();
        bay.refresh(drives());
        if (ports() != ports) portsChanged();
        check();
        changed();
        boolean disks = hardDrives();
        if (disks != spinning) { spinning = disks; show(); }
        List<Boolean> now = filled();
        if (!now.equals(shown)) { shown = now; show(); }
    }
    /** Shows a change. While it loads nobody knows yet whether there is power, and what was saved while it ran would be heard to go off and on again. */
    private void show() { if (!loading || wants() <= 0) look.run(); }

    @Override public void simulationChanged() {
        List<PartSpec> all = new ArrayList<>();
        // The OS drive stores no items and needs next to no power.
        for (int i = 0; i < OS; i++) { PartSpec p = spec(i); if (p != null) all.add(p); }
        stats = MachineStats.of(all, networks().sim());
    }

    // ------------------------------------------------------------------ running
    public MachineStats stats() { return stats; }
    public DriveBay bay() { return bay; }
    public Crontab tasks() { return tasks; }
    /** The window a player asked for with the switches on the case, while it opens. */
    private @Nullable Boolean desktop;
    /** A computer that runs from an OS drive shows its desktop, and any other the inside of its case. */
    public AbstractContainerMenu menu(int id, Inventory inventory) {
        boolean on = desktop == null ? running && os() != null : desktop;
        return on ? new DesktopMenu(id, inventory, this) : new ComputerMenu(id, inventory, this);
    }
    /** Goes from one window to the other. The caller has checked that the player may look. */
    public boolean turn(ServerPlayer player, boolean desktop) {
        this.desktop = desktop;
        try {
            return reopen(player);
        } finally {
            this.desktop = null;
        }
    }
    protected boolean reopen(ServerPlayer player) { return open(player); }
    public boolean switched() { return switched; }
    public void switched(boolean on) { if (!on && id() != 0) dropSignals(os()); switched = on; pulled = ""; host.setChanged(); check(); changed(); }
    /** The kind of slot whose part was pulled out while it ran, which shut it down, or empty. */
    public String pulled() { return pulled; }
    /** Off and on again, which clears nothing but lets a player see it start. */
    public void restart() { if (running) { running = false; tasks.power(false); look.run(); changed(); } }
    public double celsius() { return celsius; }
    public double watts() { return watts; }
    /** 0 to 1: how busy the computer is, which sets its power, its heat and the sound of its fan. */
    public double load() { return load; }
    /** The load clients are told of, in steps of {@link Hums#step}. */
    public int humStep() { return hum; }
    /** Whether it holds a drive with moving parts. */
    public boolean hardDrives() { return bay.drives().stream().anyMatch(d -> d.spec().wear() == Wear.HOURS); }
    /** Extra cooling from outside the case, in watts. */
    protected double airflow() { return CASE_COOLING.get(); }
    public double coolingWatts() { return stats.coolingWatts() + airflow(); }

    private void check() {
        boolean now = switched && stats.on() && watts > 0;
        if (now == running) return;
        running = now;
        tasks.power(now);
        look.run();
        changed();
    }

    /** The part that holds this computer back, if any. */
    public @Nullable Advice advice() {
        Network n = network();
        if (n == null || !running) return null;
        return Diagnose.worst(new Capacity(n.operations(), n.ramMb(), watts), new Demand(n.demand().operations(), n.demand().ramMb(), wants()), celsius, networks().sim()).orElse(null);
    }

    @Override public String kind() { return "siliconics.device.computer"; }
    @Override public Role role() { return Role.END; }
    @Override public int ports() { return 1 + stats.ports(); }
    @Override public boolean takesFibre(int port) {
        int first = 1;
        for (PartSpec nic : parts(PartType.NIC)) { if (port >= first && port < first + nic.ports()) return nic.gbps() >= 100; first += nic.ports(); }
        return false;
    }
    /** The built-in port is 1 Gb. The rest are as fast as their network card. */
    @Override public double portGb(int port) {
        int first = 1;
        for (PartSpec nic : parts(PartType.NIC)) { if (port >= first && port < first + nic.ports()) return nic.gbps(); first += nic.ports(); }
        return port == 0 ? 1 : Double.POSITIVE_INFINITY;
    }
    @Override public @Nullable String fault() {
        if (!pulled.isEmpty()) return "siliconics.computer.pulled_any";
        if (switched && !stats.on()) return stats.problem();
        return bay.drives().stream().anyMatch(d -> d.state() == Drive.State.FAILED) ? "siliconics.drive.failed" : null;
    }
    @Override public List<Warning> warnings() {
        List<Warning> out = new ArrayList<>();
        if (!pulled.isEmpty()) out.add(new Warning(true, Text.of("computer.pulled." + pulled)));
        else if (!stats.on()) out.add(new Warning(true, Component.translatable(stats.problem())));
        else if (!switched) out.add(new Warning(false, Text.of("overlay.off")));
        else if (!running) out.add(new Warning(true, Text.of("warning.no_power")));
        Advice a = advice();
        if (a != null) out.add(new Warning(false, Component.translatable(a.suggestion())));
        for (Drive d : bay.drives()) {
            if (d.state() == Drive.State.FAILED) out.add(new Warning(true, Text.of("drive.failed")));
            else if (d.state() == Drive.State.WORN) out.add(new Warning(false, Text.of("nas.drive.worn")));
        }
        for (Component said : tasks.warnings()) out.add(new Warning(false, said));
        return out;
    }
    @Override public int powerPorts() { return POWER_SOCKETS; }
    @Override public boolean on() { return running; }
    @Override public double wants() {
        if (!switched || !stats.on()) return 0;
        double idle = IDLE_DRAW.get();
        return Math.min(stats.supplyWatts(), stats.drawWatts() * (idle + (1 - idle) * load));
    }
    @Override public void powered(double watts) {
        // In a dip it stays on, so that the network is not built again, but it gets no work done on power it did not have.
        boolean held = holds(watts, this.watts > 0);
        if (watts > 0 || !held) this.watts = watts;
        boolean first = !looked, was = running;
        looked = true;
        if (this.watts > 0 != running) check();
        if (first && was == running) look.run();
    }
    @Override public Compute compute() {
        if (!running) return Compute.NONE;
        double speed = power() * Heat.factor(celsius, networks().sim()) * Math.min(1, stats.drawWatts() <= 0 ? 1 : stats.supplyWatts() / stats.drawWatts());
        return new Compute(stats.operationsPerTick() * speed, stats.ramMb(), 1 + stats.gpuUnits(), 0);
    }
    /** Which storage fills first. Higher goes first. */
    public int priority() { return priority; }
    public void priority(int to) {
        int next = Math.max(-99, Math.min(99, to));
        if (next == priority) return;
        priority = next;
        host.setChanged();
        changed();
    }
    /** Which storage is emptied first. Higher goes first. */
    public int take() { return take; }
    public void take(int to) {
        int next = Math.max(-99, Math.min(99, to));
        if (next == take) return;
        take = next;
        host.setChanged();
        changed();
    }
    @Override public List<Mount> mounts() { return running ? networks().storage().mounts(this, priority, take, key -> true, 0) : List.of(); }
    @Override public void joined(Network network) { wake(1); }

    /** Runs the tasks, which may be due at any tick, and looks after the rest once a second. */
    @Override public int work(Network network, long now) {
        if (lastWork == 0 || now < lastWork || now - lastWork >= SECOND) tend(network, now);
        int left = (int) (lastWork + SECOND - now), gap = tasks.tick(network, now);
        return gap == 0 ? left : Math.min(gap, left);
    }

    /** An owner who is here hears and sees it; one who is away is told when they join. */
    private void noticeFailure() {
        if (!(host instanceof Owned o) || o.owner() == null || level().getServer().getPlayerList().getPlayer(o.owner()) != null) return;
        Notices.of(level().getServer()).keep(o.owner(), Notices.drive(name(), level(), pos()));
    }

    /** Heat, drive wear and how busy it is. */
    private void tend(Network network, long now) {
        // The computer that had this drive may have been out of sight when it was fitted here.
        if (disk == null && !items.get(OS).isEmpty()) mountOs();
        double seconds = lastWork == 0 || now <= lastWork ? 1 : Math.min(600, (now - lastWork) / 20.0);
        lastWork = now;
        double have = network.operations();
        load = have <= 0 ? 0 : Math.min(1, network.demand().operations() / have);
        celsius = Heat.step(celsius, watts, coolingWatts(), ROOM.get(), seconds, networks().sim());
        Storage storage = networks().storage();
        if (storage.vault().tick(Storage.host(this), SECOND)) storage.setDirty();
        int failed = (int) bay.drives().stream().filter(d -> d.state() == Drive.State.FAILED).count();
        // The first look after loading only counts, so that an old fault does not beep again.
        if (broken >= 0 && failed > broken) {
            noticeFailure();
            Sounds.driveFailed(level(), pos());
            dev.siliconics.api.Fire.driveFailed(this);
        }
        // The lamp of a server in a rack shows a fault.
        boolean other = failed != broken;
        broken = failed;
        if (other) look.run();
        int step = Hums.step(hum, load);
        if (step != hum) { hum = step; look.run(); }
        host.setChanged();
    }

    @Override public void attached() {
        moveOldJobs();
        loading = true;
        refit();
        loading = false;
    }

    /** What a cable tester or tooltip reports as held, in KB. */
    public long usedKb() { long n = 0; for (Drive d : bay.drives()) n += d.usedKb(); return n; }
    public long capacityKb() { return (long) (stats.driveGb() * 1_000_000); }

    @Override public void save(ValueOutput out) {
        super.save(out);
        ContainerHelper.saveAllItems(out.tag(), items, true, out.registries());
        out.putBoolean("switched", switched);
        out.putInt("priority", priority);
        out.putInt("take", take);
        out.putDouble("celsius", celsius);
        if (!pulled.isEmpty()) out.putString("pulled", pulled);
        if (disk != null) out.store("os", UUIDUtil.CODEC, disk);
        tasks.save(out);
    }
    @Override public void load(ValueInput in) {
        super.load(in);
        items.clear();
        ContainerHelper.loadAllItems(in.tag(), items, in.registries());
        switched = in.getBooleanOr("switched", true);
        priority = in.getIntOr("priority", 0);
        take = in.getIntOr("take", 0);
        celsius = in.getDoubleOr("celsius", 21);
        pulled = in.getStringOr("pulled", "");
        disk = in.read("os", UUIDUtil.CODEC).orElse(null);
        tasks.load(in);
    }

    // ------------------------------------------------------------------ container
    @Override public ItemStack removeItem(int slot, int count) {
        if (id() != 0) label();
        ItemStack out = ContainerHelper.removeItem(items, slot, count);
        if (!out.isEmpty()) setChanged();
        return out;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { if (id() != 0) label(); return ContainerHelper.takeItem(items, slot); }
    @Override public int getMaxStackSize() { return 1; }
    @Override public void setChanged() { host.setChanged(); refit(); }
    @Override public NonNullList<ItemStack> slots() { return items; }
    @Override public boolean stillValid(Player player) { return !host.isRemoved() && Container.stillValidBlockEntity(host, player); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        PartSpec p = host.getLevel() == null ? null : Part.of(host.getLevel().registryAccess(), stack);
        return p != null && accepts(slot, stack, p, board());
    }

    /** Whether the network holds this thing on the drives of this computer. */
    public boolean holds(ResKey key) { return bay.drives().stream().anyMatch(d -> d.count(key) > 0); }
}
