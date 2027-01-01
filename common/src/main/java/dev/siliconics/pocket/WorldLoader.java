package dev.siliconics.pocket;

import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.Slots;
import dev.siliconics.block.Upgrades;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.core.CableType;
import dev.siliconics.core.quantum.OreMix;
import dev.siliconics.core.security.Right;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Works on the pad of quantum plates beside it. With a world disk it takes what stands on the pad on to the disk or puts it
 * back. With one of the other disks it works on the pad for as long as the disk lies in it. The sums for all of this are done by a quantum computer,
 * so one has to run on the same network.
 */
public final class WorldLoader extends MachineEntity implements MenuProvider, WorldlyContainer, Faces.Energy, Overlay, Slots, Audible {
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
    private final Buffer energy = new Buffer(Pockets.LOADER_FE.get(), this::setChanged);
    private final Upgrades modules = new Upgrades(true, this::setChanged);
    private final PowerFeed feed = new PowerFeed(this, "block.siliconics.world_loader", energy, Pockets.LOADER_RATE::get) {
        @Override public boolean canWait() { return true; }
        @Override public int ports() { return 1; }
        @Override public boolean accepts(CableType type) { return true; }
        @Override public boolean open(ServerPlayer player) { return WorldLoader.this.open(player); }
    };
    final PadJump jump = new PadJump();
    private final PadMobs mobs = new PadMobs();
    private int height = 4;
    private boolean on = true;
    private long filled;
    private Status status = Status.IDLE;
    private @Nullable Note note;
    /** Who asked for the world on the disk while it was still being loaded. */
    private @Nullable UUID waiting;
    private Pad.Found pad = new Pad.Found(null, "no_pad");

    public WorldLoader(BlockPos pos, BlockState state) { super(Pockets.LOADER.entity().get(), pos, state); }

    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.LOADER_LOOP, Sounds.AS_MADE); }

    public Buffer energy() { return energy; }
    int height() { return Math.min(height, Pockets.MAX_HEIGHT.get()); }
    boolean on() { return on; }
    public Status status() { return status; }
    @Nullable Note note() { return note; }
    /** What happened last, for the log. */
    public String said() { return note == null ? "" : note.key(); }
    Pad.Found pad() { return pad; }
    ItemStack disk() { return items.get(0); }
    boolean lost() { return disk().has(Pockets.WORLD.get()) && world() == null; }
    private @Nullable Pocket world() { return level instanceof ServerLevel s ? Pockets.on(s.getServer(), disk()) : null; }

    public void height(int blocks) { height = Math.max(1, Math.min(Pockets.MAX_HEIGHT.get(), blocks)); note = null; setChanged(); }
    public void toggle() { on = !on; setChanged(); }
    /** Sets how many qubits the disk makes this pad hold. */
    void qubits(int wanted) {
        if (!Disks.tunes(disk())) return;
        disk().set(Pockets.PAD_QUBITS.get(), Disks.hold(disk(), wanted));
        setChanged();
    }
    /** Takes these qubits, or keeps them. Every look has to ask again. */
    boolean borrow(int qubits) { return Lending.lend(feed.network(), feed.id(), disk().getHoverName(), qubits) != null; }
    /** The ores for this pad, with the one its disk favours. */
    private OreMix<Block> ores(ServerLevel level) {
        OreMix<Block> mix = PadOre.mix(level.registryAccess());
        Block chosen = Disks.ore(disk());
        if (chosen != null) mix.favour(chosen, 1 + Disks.qubits(disk()) / (double) Pockets.PAD_QUBITS_PER_WEIGHT.get());
        return mix;
    }
    /** The part of the pad the favoured ore gets, from 0 to 1. 0 if the disk favours none or no pad can make it. */
    double share(ServerLevel level) {
        Block chosen = disk().is(Pockets.ORE_DISK.get()) ? Disks.ore(disk()) : null;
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
    private boolean served() { return (Object) computer() instanceof Pockets.Keeper k && k.started(); }
    private Note unserved() { return refuse(computer() == null ? "no_computer" : "computer_off", null); }
    void look(ServerLevel level) { pad = Pad.find(level, getBlockPos()); }

    @Override public void serverTick(ServerLevel level) {
        ItemStack disk = disk();
        Pocket world = disk.isEmpty() ? null : world();
        if (world != null) Pockets.hold(level.getServer(), world.id());
        if (waiting != null && (world == null || Pockets.awake(level.getServer(), world))) {
            UUID by = waiting;
            waiting = null;
            if (world != null) load(level, by);
        }
        if (status == Status.READY && on && pad.pad() != null && level.getGameTime() % PadJump.EVERY == 0 && (Object) disk.get(Pockets.JUMP.get()) instanceof GlobalPos to) jump.tick(this, level, pad.pad(), to);
        if (pad.pad() != null) jump.glow(level, pad.pad());
        if (!Disks.works(disk)) { status = Status.IDLE; MachineBlock.lit(this, world != null); return; }
        if ((level.getGameTime() + getBlockPos().asLong()) % LOOK_EVERY != 0) return;
        status = on ? work(level, disk) : Status.OFF;
        MachineBlock.lit(this, status.good && status != Status.OFF);
    }

    // ------------------------------------------------------------------ working on the pad
    private Status work(ServerLevel level, ItemStack disk) {
        boolean wet = disk.is(Pockets.FLUID_DISK.get()), grows = disk.is(Pockets.GROWTH_DISK.get()), jumps = disk.is(Pockets.JUMP_DISK.get()), breeds = disk.is(Pockets.MOB_DISK.get());
        Fluid fluid = Disks.fluid(disk);
        EntityType<?> kind = Disks.mob(disk);
        if (wet && fluid == null) return Status.NO_FLUID;
        if (jumps && (disk.get(Pockets.JUMP.get()) == null || disk.get(Pockets.JUMP.get()).equals(GlobalPos.of(level.dimension(), getBlockPos())))) return Status.NO_TARGET;
        if (breeds && kind == null) return Status.NO_MOB;
        if (jumps && !Pockets.JUMP_ON.get() || breeds && Pockets.MOST_MOBS.get() == 0 || (grows || breeds) && Pockets.PAD_MOST_QUBITS.get() == 0) return Status.SWITCHED_OFF;
        if (jumps && level.dimension().equals(Pockets.LEVEL)) { refuse("jump_in_world", null); return Status.PAD; }
        if (!served()) return Status.NO_COMPUTER;
        look(level);
        note = null;
        if (pad.pad() == null) return Status.PAD;
        Pad p = pad.pad();
        return grows ? PadGrowth.run(this, level, p) : jumps ? jump.look(this, level, p) : breeds ? mobs.run(this, level, p, kind) : fill(level, p, fluid, wet);
    }
    private Status fill(ServerLevel level, Pad p, @Nullable Fluid fluid, boolean wet) {
        OreMix<Block> ores = wet ? null : ores(level);
        // An ore that is gone leaves a plain disk, which needs no qubits.
        if (!wet && Disks.qubits(disk()) > 0 && (Object) Disks.ore(disk()) instanceof Block chosen && ores.has(chosen) && !borrow(Disks.qubits(disk()))) return Status.NO_QUBITS;
        List<BlockPos> empty = new ArrayList<>();
        for (BlockPos at : Mover.box(p.low(), p.space(1))) {
            BlockState s = level.getBlockState(at);
            if (s.isAir() || wet && s.getBlock() == fluid.defaultFluidState().createLegacyBlock().getBlock() && !s.getFluidState().isSource()) empty.add(at.immutable());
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
        if (level.getGameTime() - filled < modules.ticks(Pockets.PAD_SECONDS.get() * 20)) return Status.COOLING;
        if (!p.mayBuild(level, owner())) { note = new Note("protected", false, p.low()); return Status.PAD; }
        if (!wet && ores.pick(() -> 0) == null) return Status.NO_ORES;
        for (int i = 0; i < n; i++) level.setBlockAndUpdate(empty.get(i), wet ? fluid.defaultFluidState().createLegacyBlock() : ores.pick(level.getRandom()::nextDouble).defaultBlockState());
        energy.extract(n * each, true);
        filled = level.getGameTime();
        setChanged();
        Sounds.play(level, getBlockPos(), Sounds.QUANTUM_LINK);
        return Status.COOLING;
    }
    /** A place beside the pad where fluid would run off, or null. */
    private static @Nullable BlockPos gap(ServerLevel level, Pad p) {
        for (BlockPos at : Mover.box(p.low(), p.space(1))) for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos beside = at.relative(d), in = beside.subtract(p.low());
            if (in.getX() >= 0 && in.getZ() >= 0 && in.getX() < p.width() && in.getZ() < p.depth()) continue;
            if (!level.getBlockState(beside).isFaceSturdy(level, beside, d.getOpposite())) return beside;
        }
        return null;
    }

    // ------------------------------------------------------------------ worlds
    private UUID ownerOr(UUID otherwise) { return owner() == null ? otherwise : owner(); }
    /** FE the next store or load takes, or 0 while there is nothing to do. */
    long cost(ServerLevel level) {
        Pocket w = world();
        if (w != null) return modules.cost(Pocket.moving(w.blocks()));
        return pad.pad() == null || !disk().is(Pockets.DISK.get()) ? 0 : modules.cost(Pocket.moving(Mover.count(level, pad.pad().low(), pad.pad().space(height()))));
    }

    Note refuse(String why, @Nullable BlockPos at) { return note = new Note(why, false, at); }

    /** Takes what stands on the pad on to the disk. Returns what happened. */
    public boolean store(ServerLevel level, UUID by) {
        look(level);
        Pad p = pad.pad();
        Vec3i size = p == null ? Vec3i.ZERO : p.space(height());
        if (!Pockets.ready(level.getServer())) refuse("no_dimension", null);
        else if (!served()) unserved();
        else if (!disk().is(Pockets.DISK.get()) || world() != null) refuse("no_blank", null);
        else if (p == null) refuse(pad.fault(), null);
        else if (p.low().getY() + height() > (level.getMaxBuildHeight() - 1)) refuse("too_high", null);
        else if (Mover.count(level, p.low(), size) == 0) refuse("nothing", null);
        else if (!ported(level, p, size)) refuse("no_port", null);
        else if ((Object) Mover.problem(level, p.low(), size, ownerOr(by)) instanceof Mover.Problem problem) refuse(problem.why(), problem.at());
        else {
            long fe = cost(level);
            if (energy.stored() < fe) { refuse("no_energy", null); return false; }
            List<Entity> inside = Mover.inside(level, p.low(), size);
            Pocket w = Pockets.store(level, p.low(), size);
            if (w == null) { refuse("in_the_way", p.low()); return false; }
            energy.extract(fe, true);
            disk().set(Pockets.WORLD.get(), w);
            Pockets.hold(level.getServer(), w.id());
            for (Entity e : inside) if (e instanceof ServerPlayer player) player.displayClientMessage(Text.of("pocket.inside"), true);
            return done(level, "stored");
        }
        return false;
    }
    /** Puts the world on the disk back on the pad, a moment later if it was not loaded. The disk is blank afterwards. */
    public boolean load(ServerLevel level, UUID by) {
        look(level);
        Pad p = pad.pad();
        Pocket w = world();
        if (w == null) refuse("no_world", null);
        else if (!served()) unserved();
        else if (p == null) refuse(pad.fault(), null);
        else if (p.width() < w.width() || p.depth() < w.depth()) refuse("pad_small", null);
        else if (p.low().getY() + w.height() > (level.getMaxBuildHeight() - 1)) refuse("too_high", null);
        else if (!p.mayBuild(level, ownerOr(by))) refuse("protected", p.low());
        else if ((Object) inTheWay(level, p, w) instanceof BlockPos at) refuse("in_the_way", at);
        else {
            long fe = cost(level);
            if (energy.stored() < fe) { refuse("no_energy", null); return false; }
            if (!Pockets.awake(level.getServer(), w)) {
                waiting = by;
                note = new Note("waking", true, null);
                return true;
            }
            if (!Pockets.release(w, level, p.low())) { refuse("in_the_way", p.low()); return false; }
            energy.extract(fe, true);
            disk().remove(Pockets.WORLD.get());
            return done(level, "loaded");
        }
        return false;
    }
    /** Whether there is a world port on the pad. Without one nothing could get into the world or out of it. */
    private static boolean ported(ServerLevel level, Pad p, Vec3i size) {
        for (BlockPos at : Mover.box(p.low(), size)) if (level.getBlockEntity(at) instanceof CableEntity c && c.parts().stream().anyMatch(WorldSocket.class::isInstance)) return true;
        return false;
    }

    /** Hands the world on the disk to the computer, which then runs it. */
    public boolean send(ServerPlayer by) {
        Pockets.Keeper to = computer();
        int slot = to == null ? -1 : to.worlds().free();
        if (world() == null) refuse("no_world", null);
        else if (to == null) unserved();
        else if (!to.allows(by, Right.MANAGE)) refuse("not_yours", null);
        else if (slot < 0) refuse("no_slot", null);
        else {
            to.worlds().put(slot, items.set(0, ItemStack.EMPTY));
            note = new Note("sent", true, null);
            setChanged();
            return true;
        }
        return false;
    }
    /** Takes a disk back out of the computer. Its world stops, and nobody in it is harmed while the disk lies here. */
    public boolean fetch(ServerPlayer by, int slot) {
        Pockets.Keeper from = computer();
        if (from == null || slot < 0 || slot >= WorldBay.SLOTS || !disk().isEmpty() || from.worlds().disk(slot).isEmpty()) return false;
        if (!from.allows(by, Right.MANAGE)) { refuse("not_yours", null); return false; }
        items.set(0, from.worlds().take(slot));
        note = null;
        setChanged();
        return true;
    }
    private static @Nullable BlockPos inTheWay(ServerLevel level, Pad p, Pocket w) {
        for (BlockPos at : Mover.box(p.low(), w.size())) if (!level.getBlockState(at).isAir()) return at.immutable();
        for (Entity e : Mover.inside(level, p.low(), w.size())) if (e instanceof Player) return e.blockPosition();
        return null;
    }
    private boolean done(ServerLevel level, String key) {
        note = new Note(key, true, null);
        setChanged();
        Sounds.play(level, getBlockPos(), Sounds.QUANTUM_LINK);
        return true;
    }

    // ------------------------------------------------------------------ block entity
    @Override protected NetDevice device() { return feed; }
    @Override public Upgrades upgrades() { return modules; }
    @Override public EnergyPort energyAt(@Nullable Direction side) { return energy.intake(); }
    @Override protected void broken(ServerLevel level, BlockPos pos) { Containers.dropContents(level, pos, this); }
    @Override protected void save(ValueOutput out) {
        ContainerHelper.saveAllItems(out.tag(), items, true);
        energy.save(out);
        out.putInt("height", height);
        out.putBoolean("on", on);
        out.putLong("filled", filled);
        mobs.save(out);
    }
    @Override protected void load(ValueInput in) {
        items.clear();
        ContainerHelper.loadAllItems(in.tag(), items);
        energy.load(in);
        height = Math.max(1, in.getIntOr("height", 4));
        on = in.getBooleanOr("on", true);
        filled = in.getLongOr("filled", 0);
        mobs.load(in);
    }

    // ------------------------------------------------------------------ container
    @Override public boolean isEmpty() { return disk().isEmpty(); }
    @Override public ItemStack removeItem(int slot, int count) { note = null; waiting = null; setChanged(); return ContainerHelper.removeItem(items, slot, count); }
    @Override public void setItem(int slot, ItemStack stack) { items.set(slot, stack); note = null; waiting = null; setChanged(); }
    @Override public int getMaxStackSize() { return 1; }
    @Override public NonNullList<ItemStack> slots() { return items; }
    @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(this, player); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return fits(stack); }
    static boolean fits(ItemStack stack) { return stack.is(Pockets.DISK.get()) || Disks.works(stack); }
    // Disks go in and out by hand only, so that a hopper cannot take a world past the rights of its owner.
    @Override public int[] getSlotsForFace(Direction side) { return new int[0]; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) { return false; }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) { return false; }

    @Override public void lines(Look look, Consumer<Component> out) {
        out.accept(Text.of(disk().isEmpty() ? "loader.insert" : !disk().is(Pockets.DISK.get()) ? "loader.status." + status.name().toLowerCase(Locale.ROOT)
                : lost() ? "loader.lost" : world() != null ? "loader.ready_load" : "loader.ready_store"));
        if (computer() == null) out.accept(Text.of("loader.no_computer"));
        out.accept(Text.of("machine.energy", Text.count(energy.stored()), Text.count(energy.capacity())));
    }

    @Override public Component getDisplayName() { return feed.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new LoaderMenu(id, inventory, this); }
}
