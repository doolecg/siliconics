package dev.siliconics.pocket;

import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.Slots;
import dev.siliconics.block.Ticks;
import dev.siliconics.block.Upgrades;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.core.CableType;
import dev.siliconics.core.quantum.OreMix;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ContainerHelper;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.EntityType;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.GlobalPos;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.mc.WorldlyContainer;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.overlay.Look;
import dev.siliconics.overlay.Overlay;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.quantum.Lending;
import dev.siliconics.quantum.PowerFeed;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/**
 * Works on the pad of quantum plates beside it. With a world disk it takes what stands on the pad on to the disk or puts it
 * back. With one of the other disks it works on the pad for as long as the disk lies in it. The sums for all of this are done by a quantum computer,
 * so one has to run on the same network.
 */
public final class WorldLoader extends MachineEntity implements Ticks, MenuProvider, WorldlyContainer, Faces.Energy, Overlay, Slots, Audible {
    static final int LOOK_EVERY = 20;

    /** What it does or waits for. The name is part of a translation key. */
    public enum Status {
        IDLE(true), OFF(true), CHARGING(true), COOLING(true), FULL(true), NO_FLUID(false), NO_ORES(false), PAD(false), NO_COMPUTER(false), NO_QUBITS(false),
        NO_PLANTS(false), RIPE(true), GROWING(true), SWITCHED_OFF(false), NO_TARGET(false), READY(true), NO_MOB(false), PEACEFUL(false), NO_ROOM(false), CROWDED(true);

        /** Whether nothing is wrong. */
        public final boolean good;
        Status(boolean good) { this.good = good; }
    }
    /** A translation key and the place it is about, or null for neither. */
    record Note(String key, boolean good, @Nullable BlockPos at) {}

    private final NonNullList<ItemStack> items = NonNullList.withSize(1, ItemStack.EMPTY);
    private final Buffer energy = new Buffer(Pockets.LOADER_FE.get(), this::markDirty);
    private final Upgrades modules = new Upgrades(true, this::markDirty);
    private final PowerFeed feed = new PowerFeed(this, "block.siliconics.world_loader", energy, Pockets.LOADER_RATE::get) {
        @Override public boolean canWait() { return true; }
        @Override public int ports() { return 1; }
        @Override public boolean accepts(CableType type) { return true; }
        @Override public boolean open(EntityPlayerMP player) { return WorldLoader.this.open(player); }
    };
    final PadJump jump = new PadJump();
    private final PadMobs mobs = new PadMobs();
    private int height = 4;
    private boolean on = true;
    private long filled;
    private Status status = Status.IDLE;
    private @Nullable Note note;
    private Pad.Found pad = new Pad.Found(null, "no_pad");

    /** For the game, which makes one this way when it reads a chunk. */
    public WorldLoader() { this(BlockPos.ORIGIN, null); }
    public WorldLoader(BlockPos pos, @Nullable IBlockState state) { super(Pockets.LOADER.entity().get(), pos, state); }

    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.LOADER_LOOP, Sounds.AS_MADE); }

    public Buffer energy() { return energy; }
    int height() { return Math.min(height, Pockets.MAX_HEIGHT.get()); }
    boolean on() { return on; }
    public Status status() { return status; }
    @Nullable Note note() { return note; }
    /** What happened last, for the log. */
    public String said() { return note == null ? "" : note.key(); }
    Pad.Found pad() { return pad; }
    ItemStack disk() { return items.getFirst(); }
    boolean lost() { return Stacks.has(disk(), Pockets.WORLD.get()) && world() == null; }
    private @Nullable Pocket world() { return world instanceof WorldServer s ? Pockets.on(s.getMinecraftServer(), disk()) : null; }

    public void height(int blocks) { height = Math.max(1, Math.min(Pockets.MAX_HEIGHT.get(), blocks)); note = null; markDirty(); }
    public void toggle() { on = !on; markDirty(); }
    /** Sets how many qubits the disk makes this pad hold. */
    void qubits(int wanted) {
        if (!Disks.tunes(disk())) return;
        Stacks.set(disk(), Pockets.PAD_QUBITS.get(), Disks.hold(disk(), wanted));
        markDirty();
    }
    /** Takes these qubits, or keeps them. Every look has to ask again. */
    boolean borrow(int qubits) { return Lending.lend(feed.network(), feed.id(), Stacks.getHoverName(disk()), qubits) != null; }
    /** The ores for this pad, with the one its disk favours. */
    private OreMix<IBlockState> ores(WorldServer level) {
        OreMix<IBlockState> mix = PadOre.mix(Levels.registryAccess(level));
        IBlockState chosen = Disks.ore(disk());
        if (chosen != null) mix.favour(chosen, 1 + Disks.qubits(disk()) / (double) Pockets.PAD_QUBITS_PER_WEIGHT.get());
        return mix;
    }
    /** The part of the pad the favoured ore gets, from 0 to 1. 0 if the disk favours none or no pad can make it. */
    double share(WorldServer level) {
        IBlockState chosen = Stacks.is(disk(), Pockets.ORE_DISK.get()) ? Disks.ore(disk()) : null;
        return chosen == null ? 0 : ores(level).share(chosen);
    }
    /** The quantum computer on the same network, where one that runs comes before one that does not, or null. */
    public Pockets.@Nullable Keeper computer() {
        Network n = feed.network();
        if (n == null) return null;
        Pockets.Keeper out = null;
        for (Pockets.Seat seat : Lending.seats(n)) if (out == null || !out.started() && seat.keeper().started()) out = seat.keeper();
        return out;
    }
    private boolean served() { return computer() instanceof Pockets.Keeper k && k.started(); }
    private Note unserved() { return refuse(computer() == null ? "no_computer" : "computer_off", null); }
    void look(WorldServer level) { pad = Pad.find(level, getPos()); }

    @Override public void serverTick(WorldServer level) {
        ItemStack disk = disk();
        Pocket world = disk.isEmpty() ? null : world();
        if (world != null) Pockets.hold(level.getMinecraftServer(), world.id());
        if (status == Status.READY && on && pad.pad() != null && level.getTotalWorldTime() % PadJump.EVERY == 0 && Stacks.get(disk, Pockets.JUMP.get()) instanceof GlobalPos to) jump.tick(this, level, pad.pad(), to);
        if (pad.pad() != null) jump.glow(level, pad.pad());
        if (!Disks.works(disk)) { status = Status.IDLE; MachineBlock.lit(this, world != null); return; }
        if ((level.getTotalWorldTime() + getPos().toLong()) % LOOK_EVERY != 0) return;
        status = on ? work(level, disk) : Status.OFF;
        MachineBlock.lit(this, status.good && status != Status.OFF);
    }

    // ------------------------------------------------------------------ working on the pad
    private Status work(WorldServer level, ItemStack disk) {
        boolean wet = Stacks.is(disk, Pockets.FLUID_DISK.get()), grows = Stacks.is(disk, Pockets.GROWTH_DISK.get()), jumps = Stacks.is(disk, Pockets.JUMP_DISK.get()), breeds = Stacks.is(disk, Pockets.MOB_DISK.get());
        Fluid fluid = Disks.fluid(disk);
        EntityType<?> kind = Disks.mob(disk);
        if (wet && fluid == null) return Status.NO_FLUID;
        if (jumps && (Stacks.get(disk, Pockets.JUMP.get()) == null || Stacks.get(disk, Pockets.JUMP.get()).equals(GlobalPos.of(Levels.dimension(level), getPos())))) return Status.NO_TARGET;
        if (breeds && kind == null) return Status.NO_MOB;
        if (jumps && !Pockets.JUMP_ON.get() || breeds && Pockets.MOST_MOBS.get() == 0 || (grows || breeds) && Pockets.PAD_MOST_QUBITS.get() == 0) return Status.SWITCHED_OFF;
        if (jumps && Levels.dimension(level).equals(Pockets.LEVEL)) { refuse("jump_in_world", null); return Status.PAD; }
        if (!served()) return Status.NO_COMPUTER;
        look(level);
        note = null;
        if (pad.pad() == null) return Status.PAD;
        Pad p = pad.pad();
        return grows ? PadGrowth.run(this, level, p) : jumps ? jump.look(this, level, p) : breeds ? mobs.run(this, level, p, kind) : fill(level, p, fluid, wet);
    }
    private Status fill(WorldServer level, Pad p, @Nullable Fluid fluid, boolean wet) {
        OreMix<IBlockState> ores = wet ? null : ores(level);
        // An ore that is gone leaves a plain disk, which needs no qubits.
        if (!wet && Disks.qubits(disk()) > 0 && Disks.ore(disk()) instanceof IBlockState chosen && ores.has(chosen) && !borrow(Disks.qubits(disk()))) return Status.NO_QUBITS;
        List<BlockPos> empty = new ArrayList<>();
        for (BlockPos at : Mover.box(p.low(), p.space(1))) {
            IBlockState s = level.getBlockState(at);
            if (States.isAir(s) || wet && s.getBlock() == fluid.defaultFluidState().createLegacyBlock().getBlock() && !States.getFluidState(s).isSource()) empty.add(at.toImmutable());
        }
        if (empty.isEmpty()) return Status.FULL;
        if (wet) {
            BlockPos gap = gap(level, p);
            if (gap != null) { note = new Note("rim_open", false, gap); return Status.PAD; }
        }
        long each = modules.cost((wet ? Pockets.FLUID_FE : Pockets.ORE_FE).get());
        // It pays for the whole pad at once, or for as much of it as its store can hold.
        int n = each == 0 ? empty.size() : (int) Math.min(empty.size(), energy.capacity() / each);
        if (energy.stored() < n * each || n == 0) return Status.CHARGING;
        if (level.getTotalWorldTime() - filled < modules.ticks(Pockets.PAD_SECONDS.get() * 20)) return Status.COOLING;
        if (!p.mayBuild(level, owner())) { note = new Note("protected", false, p.low()); return Status.PAD; }
        if (!wet && ores.pick(() -> 0) == null) return Status.NO_ORES;
        for (int i = 0; i < n; i++) level.setBlockState(empty.get(i), wet ? fluid.defaultFluidState().createLegacyBlock() : ores.pick(level.rand::nextDouble));
        energy.extract(n * each, true);
        filled = level.getTotalWorldTime();
        markDirty();
        Sounds.play(level, getPos(), Sounds.QUANTUM_LINK);
        return Status.COOLING;
    }
    /** A place beside the pad where fluid would run off, or null. */
    private static @Nullable BlockPos gap(WorldServer level, Pad p) {
        for (BlockPos at : Mover.box(p.low(), p.space(1))) for (EnumFacing d : EnumFacing.Plane.HORIZONTAL) {
            BlockPos beside = at.offset(d), in = beside.subtract(p.low());
            if (in.getX() >= 0 && in.getZ() >= 0 && in.getX() < p.width() && in.getZ() < p.depth()) continue;
            if (!States.isFaceSturdy(level.getBlockState(beside), level, beside, d.getOpposite())) return beside;
        }
        return null;
    }

    // ------------------------------------------------------------------ worlds
    private UUID ownerOr(UUID otherwise) { return owner() == null ? otherwise : owner(); }
    /** FE the next store or load takes, or 0 while there is nothing to do. */
    long cost(WorldServer level) {
        Pocket w = world();
        if (w != null) return modules.cost(Pocket.moving(w.blocks()));
        return pad.pad() == null || !Stacks.is(disk(), Pockets.DISK.get()) ? 0 : modules.cost(Pocket.moving(Mover.count(level, pad.pad().low(), pad.pad().space(height()))));
    }

    Note refuse(String why, @Nullable BlockPos at) { return note = new Note(why, false, at); }

    /** Takes what stands on the pad on to the disk. Returns what happened. */
    public boolean store(WorldServer level, UUID by) {
        look(level);
        Pad p = pad.pad();
        Vec3i size = p == null ? Vec3i.NULL_VECTOR : p.space(height());
        if (!Pockets.ready(level.getMinecraftServer())) refuse("no_dimension", null);
        else if (!served()) unserved();
        else if (!Stacks.is(disk(), Pockets.DISK.get()) || world() != null) refuse("no_blank", null);
        else if (p == null) refuse(pad.fault(), null);
        else if (p.low().getY() + height() > (Levels.getMaxBuildHeight(level) - 1)) refuse("too_high", null);
        else if (Mover.count(level, p.low(), size) == 0) refuse("nothing", null);
        else if (!ported(level, p, size)) refuse("no_port", null);
        else if (Mover.problem(level, p.low(), size, ownerOr(by)) instanceof Mover.Problem problem) refuse(problem.why(), problem.at());
        else {
            long fe = cost(level);
            if (energy.stored() < fe) { refuse("no_energy", null); return false; }
            List<Entity> inside = Mover.inside(level, p.low(), size);
            Pocket w = Pockets.store(level, p.low(), size);
            if (w == null) { refuse("in_the_way", p.low()); return false; }
            energy.extract(fe, true);
            Stacks.set(disk(), Pockets.WORLD.get(), w);
            Pockets.hold(level.getMinecraftServer(), w.id());
            for (Entity e : inside) if (e instanceof EntityPlayerMP player) Players.displayClientMessage(player, Text.of("pocket.inside"), true);
            return done(level, "stored");
        }
        return false;
    }
    /** Puts the world on the disk back on the pad. The disk is blank afterwards. */
    public boolean load(WorldServer level, UUID by) {
        look(level);
        Pad p = pad.pad();
        Pocket w = world();
        if (w == null) refuse("no_world", null);
        else if (!served()) unserved();
        else if (p == null) refuse(pad.fault(), null);
        else if (p.width() < w.width() || p.depth() < w.depth()) refuse("pad_small", null);
        else if (p.low().getY() + w.height() > (Levels.getMaxBuildHeight(level) - 1)) refuse("too_high", null);
        else if (!p.mayBuild(level, ownerOr(by))) refuse("protected", p.low());
        else if (inTheWay(level, p, w) instanceof BlockPos at) refuse("in_the_way", at);
        else {
            long fe = cost(level);
            if (energy.stored() < fe) { refuse("no_energy", null); return false; }
            if (!Pockets.release(w, level, p.low())) { refuse("in_the_way", p.low()); return false; }
            energy.extract(fe, true);
            Stacks.remove(disk(), Pockets.WORLD.get());
            return done(level, "loaded");
        }
        return false;
    }
    /** Whether there is a world port on the pad. Without one nothing could get into the world or out of it. */
    private static boolean ported(WorldServer level, Pad p, Vec3i size) {
        for (BlockPos at : Mover.box(p.low(), size)) if (level.getTileEntity(at) instanceof CableEntity c && c.parts().stream().anyMatch(WorldSocket.class::isInstance)) return true;
        return false;
    }

    /** Hands the world on the disk to the computer, which then runs it. */
    public boolean send(EntityPlayerMP by) {
        Pockets.Keeper to = computer();
        int slot = to == null ? -1 : to.worlds().free();
        if (world() == null) refuse("no_world", null);
        else if (to == null) unserved();
        else if (!to.allows(by, Right.MANAGE)) refuse("not_yours", null);
        else if (slot < 0) refuse("no_slot", null);
        else {
            to.worlds().put(slot, items.set(0, ItemStack.EMPTY));
            note = new Note("sent", true, null);
            markDirty();
            return true;
        }
        return false;
    }
    /** Takes a disk back out of the computer. Its world stops, and nobody in it is harmed while the disk lies here. */
    public boolean fetch(EntityPlayerMP by, int slot) {
        Pockets.Keeper from = computer();
        if (from == null || slot < 0 || slot >= WorldBay.SLOTS || !disk().isEmpty() || from.worlds().disk(slot).isEmpty()) return false;
        if (!from.allows(by, Right.MANAGE)) { refuse("not_yours", null); return false; }
        items.set(0, from.worlds().take(slot));
        note = null;
        markDirty();
        return true;
    }
    private static @Nullable BlockPos inTheWay(WorldServer level, Pad p, Pocket w) {
        for (BlockPos at : Mover.box(p.low(), w.size())) if (!States.isAir(level.getBlockState(at))) return at.toImmutable();
        for (Entity e : Mover.inside(level, p.low(), w.size())) if (e instanceof EntityPlayer) return Entities.blockPosition(e);
        return null;
    }
    private boolean done(WorldServer level, String key) {
        note = new Note(key, true, null);
        markDirty();
        Sounds.play(level, getPos(), Sounds.QUANTUM_LINK);
        return true;
    }

    // ------------------------------------------------------------------ block entity
    @Override protected NetDevice device() { return feed; }
    @Override public Upgrades upgrades() { return modules; }
    @Override public EnergyPort energyAt(@Nullable EnumFacing side) { return energy.intake(); }
    @Override protected void broken(WorldServer level, BlockPos pos) { Containers.dropContents(level, pos, this); }
    @Override protected void save(ValueOutput out) {
        ContainerHelper.saveAllItems(out.tag(), items, true, out.registries());
        energy.save(out);
        out.putInt("height", height);
        out.putBoolean("on", on);
        out.putLong("filled", filled);
        mobs.save(out);
    }
    @Override protected void load(ValueInput in) {
        items.clear();
        ContainerHelper.loadAllItems(in.tag(), items, in.registries());
        energy.load(in);
        height = Math.max(1, in.getIntOr("height", 4));
        on = in.getBooleanOr("on", true);
        filled = in.getLongOr("filled", 0);
        mobs.load(in);
    }

    // ------------------------------------------------------------------ container
    @Override public boolean isEmpty() { return disk().isEmpty(); }
    @Override public ItemStack decrStackSize(int slot, int count) { note = null; markDirty(); return ContainerHelper.removeItem(items, slot, count); }
    @Override public void setInventorySlotContents(int slot, ItemStack stack) { items.set(slot, stack); note = null; markDirty(); }
    @Override public int getInventoryStackLimit() { return 1; }
    @Override public NonNullList<ItemStack> slots() { return items; }
    @Override public boolean isUsableByPlayer(EntityPlayer player) { return Containers.stillValidBlockEntity(this, player); }
    @Override public boolean isItemValidForSlot(int slot, ItemStack stack) { return Stacks.is(stack, Pockets.DISK.get()) || Disks.works(stack); }
    // Disks go in and out by hand only, so that a hopper cannot take a world past the rights of its owner.
    @Override public int[] getSlotsForFace(EnumFacing side) { return new int[0]; }
    @Override public boolean canInsertItem(int slot, ItemStack stack, @Nullable EnumFacing side) { return false; }
    @Override public boolean canExtractItem(int slot, ItemStack stack, EnumFacing side) { return false; }

    @Override public void lines(Look look, Consumer<Component> out) {
        out.accept(Text.of(disk().isEmpty() ? "loader.insert" : !Stacks.is(disk(), Pockets.DISK.get()) ? "loader.status." + status.name().toLowerCase(Locale.ROOT)
                : lost() ? "loader.lost" : world() != null ? "loader.ready_load" : "loader.ready_store"));
        if (computer() == null) out.accept(Text.of("loader.no_computer"));
        out.accept(Text.of("machine.energy", Text.count(energy.stored()), Text.count(energy.capacity())));
    }

    @Override public Component title() { return feed.name(); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new LoaderMenu(id, inventory, this); }
}
