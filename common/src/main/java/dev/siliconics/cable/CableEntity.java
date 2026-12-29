package dev.siliconics.cable;

import dev.siliconics.Saves;
import dev.siliconics.block.BoxCache;
import dev.siliconics.block.BoxSource;
import dev.siliconics.block.ModelBox;
import dev.siliconics.core.CableType;
import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import dev.siliconics.core.Turn;
import dev.siliconics.core.cable.Aabb;
import dev.siliconics.core.cable.Box;
import dev.siliconics.core.cable.Occupancy;
import dev.siliconics.core.cable.Places;
import dev.siliconics.core.cable.Way;
import dev.siliconics.mc.BaseBlockEntity;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.ExtraCodecs;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.HolderLookup;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.NbtOps;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.ProblemReporter;
import dev.siliconics.mc.Shapes;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.States;
import dev.siliconics.mc.TagValueInput;
import dev.siliconics.mc.TagValueOutput;
import dev.siliconics.mc.UUIDUtil;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.mc.VoxelShape;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Owned;
import dev.siliconics.network.RunInfo;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Up to nine strands and one part on each side. It stores what it shows and does no work of its own. */
public final class CableEntity extends BaseBlockEntity implements DeviceHost, BoxSource, Owned, Faces.Energy, Faces.Intakes, Faces.Accesses {
    /** What a player points at inside the block: one strand, one part, or the cover. */
    public record Target(@Nullable Strand strand, @Nullable CablePart part, double distance, VoxelShape shape) {}

    private static final double REACH = 8;
    /** The item of a frame, given back when it comes off. */
    public static Supplier<ItemStack> coverItem = () -> ItemStack.EMPTY;
    /** Told when a frame looks like something else, since a room may be built of such walls. */
    public static java.util.function.BiConsumer<World, BlockPos> disguised = (level, pos) -> {};

    /** A client replaces these two as a whole when it loads, because other threads draw from them. */
    private volatile List<Strand> strands = new ArrayList<>();
    private volatile Map<Side, CablePart> parts = new EnumMap<>(Side.class);
    /** Only the server knows them. A client sees them in the strands. */
    private final List<Joint> joints = new ArrayList<>();
    /** Sides where the block next door has a socket of its own. Kept with the look, because chunks are drawn on other threads. */
    private volatile int seats;
    /** Whether it is a frame in a wall, which stays when the last cable leaves. */
    private boolean frame;
    private @Nullable IBlockState cover;
    private @Nullable NBTTagCompound coverData;
    private volatile Platform.@Nullable CoverModel coverModel;
    /** A saved cover whose block this game does not have. It is saved again as it was, so that it comes back with its mod. */
    private @Nullable NBTBase lostCover;
    private boolean conduit;
    private @Nullable UUID owner;
    /** Where the block was when it was saved, or null for one that has not been saved yet. */
    private @Nullable BlockPos was;
    private boolean travelled;

    private final BoxCache boxes = new BoxCache();
    private @Nullable VoxelShape shape;

    /** For the game, which makes one this way when it reads a chunk. */
    public CableEntity() { this(BlockPos.ORIGIN, null); }
    public CableEntity(BlockPos pos, @Nullable IBlockState state) { super(Cables.ENTITY.get(), pos, state); }

    BlockPos was() { return was == null ? getPos() : was; }
    /** Where another mod carried this block from, until {@link #settled} is called, or null. */
    @Nullable BlockPos cameFrom() { return travelled ? was() : null; }
    void settled() { travelled = false; }

    /** Moves every part to the side it is on now that the block has been turned round. Call before its devices join. */
    void turn(Turn turn) {
        List<CablePart> old = List.copyOf(parts.values());
        parts.clear();
        for (CablePart p : old) {
            TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, Levels.registryAccess(world));
            p.saveLook(out);
            p.device().save(out);
            p.save(out);
            ValueInput in = TagValueInput.create(ProblemReporter.DISCARDING, Levels.registryAccess(world), out.buildResult());
            CablePart next = p.kind.make().apply(this, turn.apply(p.side));
            next.loadLook(in);
            next.device().load(in);
            next.load(in);
            next.device().turnedFrom(p.device().slot);
            next.turned(d -> EnumFacing.values()[turn.apply(Side.ALL[d.ordinal()]).ordinal()]);
            parts.put(next.side, next);
        }
        lookChanged();
    }

    public List<Strand> strands() { return strands; }
    public @Nullable Strand strand(int run) { for (Strand s : strands) if (s.run() == run) return s; return null; }
    public @Nullable CablePart part(Side side) { return parts.get(side); }
    public @Nullable CablePart part(EnumFacing side) { return parts.get(Side.ALL[side.ordinal()]); }
    public java.util.Collection<CablePart> parts() { return parts.values(); }
    /** Whether a frame is round it, with or without a disguise. */
    public boolean framed() { return frame; }
    /** Puts a frame round whatever is here. */
    public void frame() {
        frame = true;
        lookChanged();
    }
    /** The block its frame is made to look like, or null. */
    public @Nullable IBlockState cover() { return cover; }
    /** Gives it a frame that looks like this block, or takes the look off the one it has. */
    public void cover(@Nullable IBlockState cover) {
        cover(cover, null);
    }

    void cover(@Nullable IBlockState cover, @Nullable NBTTagCompound data) {
        this.cover = cover;
        coverData = data;
        frame |= cover != null;
        lostCover = null;
        lookChanged();
        if (world != null) disguised.accept(world, getPos());
    }
    public Platform.@Nullable CoverModel coverModel() { return coverModel; }

    @Nullable NBTTagCompound coverData() { return coverData; }

    public ItemStack coverStack() {
        if (cover == null) return ItemStack.EMPTY;
        if (coverData != null && world != null) {
            var input = TagValueInput.create(ProblemReporter.DISCARDING, Levels.registryAccess(world), coverData);
            return input.read("item", GameCodecs.STACK).orElse(ItemStack.EMPTY);
        }
        return new ItemStack(cover.getBlock(), 1, cover.getBlock().damageDropped(cover));
    }

    ItemStack coverMaterialStack() {
        return coverData == null || world == null ? ItemStack.EMPTY : Stacks.parseOptional(Levels.registryAccess(world), coverData.getCompoundTag("material"));
    }

    private void rebuildCoverModel() {
        if (world == null || !world.isRemote) return;
        TileEntity entity = cover == null || coverData == null ? null : CableWall.renderEntity(world, getPos(), cover, coverData);
        coverModel = entity == null ? null : Platform.GET.coverModel(entity);
    }

    private void dropFrame(WorldServer server, BlockPos pos) {
        States.popResource(server, pos, coverStack());
        States.popResource(server, pos, coverMaterialStack());
        if (frame) States.popResource(server, pos, coverItem.get());
    }
    /** Takes the look off the frame and then the frame itself, one at a time or both at once. */
    public void uncover(boolean both, boolean drop) {
        if (!frame || !(world instanceof WorldServer server)) return;
        boolean first = cover != null && !both;
        if (first) {
            if (drop) {
                States.popResource(server, getPos(), coverStack());
                States.popResource(server, getPos(), coverMaterialStack());
            }
        } else {
            if (drop) dropFrame(server, getPos());
            frame = false;
        }
        cover(null);
        if (bare()) vanish();
    }
    public boolean conduit() { return conduit; }
    public void conduit(boolean on) { conduit = on; lookChanged(); }
    public boolean isEmpty() { return strands.isEmpty() && parts.isEmpty(); }
    /** Whether nothing is left that needs the block. */
    private boolean bare() { return isEmpty() && !frame; }
    public Cell cell() { return RunInfo.cell(getPos()); }

    // ------------------------------------------------------------------ devices
    @Override public void devices(Consumer<NetDevice> seen) { for (CablePart p : parts.values()) seen.accept(p.device()); joints.forEach(seen); }
    @Nullable Joint joint(long device) { for (Joint j : joints) if (j.id() == device) return j; return null; }
    /** Joins another cable to one that passes here. Returns the joint, which is made if there is none yet, or null if that is refused. */
    @Nullable Joint join(Networks networks, Strand s) {
        if (s.joint() != 0) return joint(s.joint());
        int slot = Joint.SLOTS;
        while (slotTaken(slot)) slot++;
        Joint made = new Joint(this, slot, s.type());
        joints.add(made);
        if (networks.split(s.run(), cell(), made)) return made;
        joints.remove(made);
        networks.remove(made);
        return null;
    }
    private boolean slotTaken(int slot) { for (Joint j : joints) if (j.slot == slot) return true; return false; }
    /** A joint with one cable left joins nothing, and that cable leads nowhere. */
    private void dropJoints(Networks networks) {
        for (Joint j : List.copyOf(joints)) if (networks.graph().runsOf(j.id()).size() < 2 && joints.remove(j)) networks.remove(j);
    }
    /** Parts are reached from inside the block. A cable from next door cannot plug into them. */
    @Override public @Nullable NetDevice deviceAt(EnumFacing side, double y) { return null; }
    @Override public @Nullable UUID owner() { return owner; }
    @Override public void owner(UUID owner) { this.owner = owner; markDirty(); }
    /** A plate takes energy every tick, and each time says so here. */
    @Override public void markDirty() { dev.siliconics.block.MachineEntity.saved(this); }

    // ------------------------------------------------------------------ changes, server only
    /** Brings the strand of one run in line with the networks. Removes the block if nothing is left in it. */
    void refresh(Networks networks, int run, @Nullable RunInfo info) {
        int at = -1;
        for (int i = 0; i < strands.size(); i++) if (strands.get(i).run() == run) at = i;
        int index = info == null ? -1 : info.cells().indexOf(cell());
        if (index < 0) { if (at >= 0) strands.remove(at); }
        else {
            Strand s = Strand.of(info, index, (c, side) -> stop(c, side, info.place()));
            if (at < 0) strands.add(s); else strands.set(at, s);
        }
        dropTemporaryParts(networks);
        dropJoints(networks);
        seats = seatsNow();
        if (bare()) vanish(); else lookChanged();
    }

    private boolean dropTemporaryParts(Networks networks) {
        boolean changed = false;
        for (CablePart p : List.copyOf(parts.values())) {
            if (!p.temporary() || strands.stream().anyMatch(s -> s.plugs(p.side))) continue;
            parts.remove(p.side);
            networks.remove(p.device());
            changed = true;
        }
        return changed;
    }

    /** Removes the empty block. */
    private void vanish() {
        if (world != null && world.getTileEntity(getPos()) == this) world.setBlockState(getPos(), Blocks.AIR.getDefaultState(), 3);
    }

    /** The sides where a plug meets a block that has a socket of its own. */
    private int seatsNow() {
        int out = 0;
        if (world != null) for (Strand s : strands) for (Way w : s.ways()) if (w.plug()) {
            EnumFacing to = EnumFacing.values()[w.side().ordinal()];
            BlockPos at = getPos().offset(to);
            if (world.isBlockLoaded(at) && Cables.ownSocket.depth(world.getBlockState(at), to.getOpposite(), Places.point(s.place())) > 0) out |= 1 << w.side().ordinal();
        }
        return out;
    }

    /** Where a cable ends on a side. Below 0 it runs on past the block. Subtracting keeps a plain 0 from turning into -0, which would not equal it. */
    private double stop(Cell cell, Side side, int place) {
        CablePart p = parts.get(side);
        return !cell.equals(cell()) ? 0 : p == null ? 0 - gap(side, place) : depth(p);
    }

    /** Sixteenths of a block between this block and the body of the device next to it, such as a case that is narrower than a block. */
    private double gap(Side side, int place) {
        EnumFacing out = EnumFacing.values()[side.ordinal()];
        BlockPos at = getPos().offset(out);
        if (world == null || !world.isBlockLoaded(at) || !(world.getTileEntity(at) instanceof DeviceHost) || world.getTileEntity(at) instanceof CableEntity) return 0;
        double[] point = Places.point(place);
        double own = Cables.ownSocket.depth(world.getBlockState(at), out.getOpposite(), point);
        if (own > 0) return own;
        VoxelShape body = States.getShape(world.getBlockState(at), world, at);
        if (body.isEmpty()) return 0;
        Vec3d from = Positions.relative(new Vec3d(at.getX() + point[0] / 16, at.getY() + point[1] / 16, at.getZ() + point[2] / 16), out, -0.5 - offset(point, side));
        BlockHitResult hit = body.clip(Positions.relative(from, out, -0.01), Positions.relative(from, out, 1), at);
        // A plug that would pass over or beside the body goes as deep as the body's nearest side.
        double deep = hit != null ? Math.abs(Positions.get(hit.getLocation(), out.getAxis()) - Positions.get(from, out.getAxis()))
                : side.sign() > 0 ? body.min(out.getAxis()) : 1 - body.max(out.getAxis());
        return Math.clamp(deep * 16, 0, 12);
    }
    /** How far a place lies from the middle of the block towards a side, in blocks. */
    private static double offset(double[] point, Side side) { return (point[side.axis()] / 16 - 0.5) * side.sign(); }

    public static double depth(CablePart p) { return p.room().getFirst().z1(); }

    /** Fastens a part to its side, which must be free. The caller attaches its device and calls {@link #lookChanged}. */
    public void put(CablePart part) { parts.put(part.side, part); }

    /** Takes a part off. Its device leaves the network. */
    public void remove(CablePart part, boolean careful, boolean drop) {
        if (!(world instanceof WorldServer server) || parts.get(part.side) != part) return;
        List<ItemStack> drops = drop ? part.drops(careful) : part.contents();
        parts.remove(part.side);
        Networks.of(server.getMinecraftServer()).remove(part.device());
        for (ItemStack s : drops) States.popResource(server, getPos(), s);
        if (bare()) vanish(); else lookChanged();
    }

    /** Called when the block itself is removed: cuts everything in it. */
    public void preRemoveSideEffects(BlockPos pos, IBlockState state) {
        if (!(world instanceof WorldServer server)) return;
        Networks n = Networks.of(server.getMinecraftServer());
        List<Strand> cut = List.copyOf(strands);
        List<CablePart> off = List.copyOf(parts.values());
        List<Joint> apart = List.copyOf(joints);
        strands.clear();
        parts.clear();
        joints.clear();
        for (Strand s : cut) n.cut(s.run(), server, pos, true);
        apart.forEach(n::remove);
        for (CablePart p : off) {
            for (ItemStack s : p.drops(false)) States.popResource(server, pos, s);
            n.remove(p.device());
        }
        if (conduit) States.popResource(server, pos, Stacks.of(Cables.CONDUIT.get()));
        dropFrame(server, pos);
        if (frame) disguised.accept(world, pos);
    }

    /** Called once the block has joined its world: drops strands of runs that no longer exist. */
    void check(Networks networks) {
        boolean changed = false;
        for (Strand s : List.copyOf(strands)) {
            RunInfo info = networks.run(s.run());
            if (info == null || !info.cells().contains(cell())) { strands.remove(s); changed = true; continue; }
            if (!world.isAreaLoaded(getPos().add(-1, -1, -1), getPos().add(1, 1, 1))) continue;
            // What it is plugged into may have another shape than when the cable was laid.
            Strand now = Strand.of(info, info.cells().indexOf(cell()), (c, side) -> stop(c, side, info.place()));
            if (!now.equals(s)) { strands.set(strands.indexOf(s), now); changed = true; }
        }
        changed |= dropTemporaryParts(networks);
        dropJoints(networks);
        int had = seats;
        seats = seatsNow();
        changed |= had != seats;
        if (bare()) vanish(); else if (changed || solid() != getBlockState().getValue(CableBlock.SOLID)) lookChanged();
    }

    /** Whether it keeps light out, as a wall does. */
    private boolean solid() { return frame && (cover == null || States.canOcclude(cover)); }

    public void lookChanged() {
        boxes.changed();
        shape = null;
        markDirty();
        if (world instanceof WorldServer server) {
            // Light goes by the state of a block and knows nothing of what is in it.
            if (server.getTileEntity(getPos()) == this && solid() != getBlockState().getValue(CableBlock.SOLID)) server.setBlockState(getPos(), getBlockState().withProperty(CableBlock.SOLID, solid()), 3);
            server.notifyBlockUpdate(getPos(), getBlockState(), getBlockState(), 2);
            Levels.updateNeighborsAt(server, getPos(), getBlockState().getBlock());
            Platform.GET.facesChanged(server, getPos());
        }
    }

    /** A part shows another light and has the shape it had, so only players hear of it: no block beside this one has to. */
    public void lightChanged() {
        boxes.changed();
        markDirty();
        if (world instanceof WorldServer server) server.notifyBlockUpdate(getPos(), getBlockState(), getBlockState(), 2);
    }

    @Override public void setWorld(World level) { super.setWorld(level); rebuildCoverModel(); Networks.arrive(this); }
    @Override public void validate() { super.validate(); if (world != null) Networks.arrive(this); }
    @Override public void invalidate() { Networks.leave(this); super.invalidate(); }

    @Override public @Nullable EnergyPort energyAt(@Nullable EnumFacing side) { CablePart p = side == null ? null : part(side); return p == null ? null : p.energy(); }

    @Override public Faces.@Nullable Intake intakeAt(@Nullable EnumFacing side) { CablePart p = side == null ? null : part(side); return p == null ? null : p.intake(); }
    @Override public Faces.@Nullable Access accessAt(@Nullable EnumFacing side, boolean fluid) { CablePart p = side == null ? null : part(side); return p == null ? null : p.access(fluid); }

    // ------------------------------------------------------------------ look and shape
    void occupy(Occupancy into) {
        occupy(into, Set.of());
    }
    /** The same without the strands of some runs. */
    void occupy(Occupancy into, Set<Integer> without) {
        for (Strand s : strands) if (!without.contains(s.run())) into.add(cell(), s.boxes());
        for (CablePart p : parts.values()) occupy(into, p);
    }
    static void occupy(Occupancy into, CablePart p) {
        Cell at = p.cable.cell();
        for (ModelBox b : p.room()) { AxisAlignedBB a = toSide(b, p.side); into.addPart(at, p.side, new Aabb(a.minX * 16, a.minY * 16, a.minZ * 16, a.maxX * 16, a.maxY * 16, a.maxZ * 16)); }
    }

    /** Where a box drawn for the north side lies on another side, in blocks. */
    static AxisAlignedBB toSide(ModelBox b, Side side) {
        ModelBox t = PartLook.turn(b, side);
        return new AxisAlignedBB(t.x0() / 16, t.y0() / 16, t.z0() / 16, t.x1() / 16, t.y1() / 16, t.z1() / 16);
    }

    private static VoxelShape shapeOf(Strand s) {
        VoxelShape out = Shapes.empty();
        for (Box b : s.boxes()) {
            Aabb a = b.bounds();
            out = Shapes.or(out, Shapes.create(clip(a.x0()), clip(a.y0()), clip(a.z0()), clip(a.x1()), clip(a.y1()), clip(a.z1())));
        }
        return out;
    }
    private static double clip(double v) { return Math.max(0, Math.min(1, v / 16)); }
    /** A part may reach on to the block it lies on, but only what is in this block can be clicked. */
    private static final AxisAlignedBB BLOCK = new AxisAlignedBB(0, 0, 0, 1, 1, 1);
    private static VoxelShape shapeOf(CablePart p) {
        VoxelShape out = Shapes.empty();
        for (ModelBox b : p.boxes()) if (!b.flat()) out = Shapes.or(out, Shapes.create(toSide(b, p.side).intersect(BLOCK)));
        return out;
    }

    /** Everything in the block. */
    public VoxelShape shape() {
        if (shape != null) return shape;
        if (frame || conduit) return shape = Shapes.block();
        VoxelShape out = Shapes.empty();
        for (Strand s : strands) out = Shapes.or(out, shapeOf(s));
        for (CablePart p : parts.values()) out = Shapes.or(out, shapeOf(p));
        return shape = out.isEmpty() ? Shapes.block() : out;
    }

    /** The strand or part in front of someone's eyes, or null. */
    public @Nullable Target target(Entity who) {
        Vec3d from = Entities.getEyePosition(who), to = from.add(who.getLook(1).scale(REACH));
        return target(from, to);
    }

    public @Nullable Target target(Vec3d from, Vec3d to) {
        Target best = null;
        boolean hidden = frame || conduit;
        for (CablePart p : parts.values()) best = nearer(best, shapeOf(p), from, to, null, p);
        if (!hidden) for (Strand s : strands) best = nearer(best, shapeOf(s), from, to, s, null);
        if (hidden && (best == null || frame)) best = nearer(null, Shapes.block(), from, to, null, best == null ? null : best.part());
        return best;
    }

    private @Nullable Target nearer(@Nullable Target best, VoxelShape shape, Vec3d from, Vec3d to, @Nullable Strand s, @Nullable CablePart p) {
        var hit = shape.clip(from, to, getPos());
        if (hit == null) return best;
        double d = hit.getLocation().squareDistanceTo(from);
        return best == null || d < best.distance() ? new Target(s, p, d, shape) : best;
    }

    @Override public List<ModelBox> boxes() { return boxes.get(this::draw); }
    private List<ModelBox> draw() {
        List<ModelBox> out = new ArrayList<>();
        if (frame) {
            // A disguise draws the model of its block. What is behind glass can be seen.
            if (cover == null) out.add(ModelBox.of(0, 0, 0, 16, 16, 16, CableWall.TEXTURE));
            for (Side side : Side.ALL) CableWall.collar(List.copyOf(strands), side, out);
            if (solid()) return List.copyOf(out);
        }
        if (conduit) out.add(ModelBox.of(0, 0, 0, 16, 16, 16, "block/conduit_block"));
        else {
            List<Strand> now = List.copyOf(strands);
            for (Strand s : now) for (Box b : s.boxes()) out.add(StrandLook.box(b, s));
            int own = seats;
            StrandLook.sockets(now, side -> (own >> side.ordinal() & 1) != 0, out);
            StrandLook.joints(now, out);
            StrandLook.strap(now, getPos(), out);
        }
        for (CablePart p : List.copyOf(parts.values())) for (ModelBox b : p.boxes()) out.add(PartLook.turn(b, p.side));
        return List.copyOf(out);
    }

    // ------------------------------------------------------------------ saving
    private void saveLook(ValueOutput out) {
        out.store("strands", Strand.CODEC.listOf(), List.copyOf(strands));
        if (seats != 0) out.putInt("seats", seats);
        out.storeNullable("cover", GameCodecs.STATE, cover);
        if (cover != null) out.storeNullable("cover_data", GameCodecs.TAG, coverData);
        if (frame && cover == null) out.putBoolean("frame", true);
        if (conduit) out.putBoolean("conduit", true);
        for (CablePart p : parts.values()) {
            ValueOutput o = out.child("part_" + p.side.name().toLowerCase(java.util.Locale.ROOT));
            o.putString("kind", p.kind.id());
            p.saveLook(o);
        }
    }

    @Override protected void saveAdditional(NBTTagCompound tag, HolderLookup.Provider registries) {
        ValueOutput out = ValueOutput.of(tag, registries);
        super.saveAdditional(tag, registries);
        Saves.write(out);
        saveLook(out);
        if (lostCover != null) {
            out.tag().setTag("cover", lostCover);
            out.storeNullable("cover_data", GameCodecs.TAG, coverData);
        }
        out.putLong("at", getPos().toLong());
        out.storeNullable("owner", UUIDUtil.CODEC, owner);
        for (CablePart p : parts.values()) {
            ValueOutput o = out.child("data_" + p.side.name().toLowerCase(java.util.Locale.ROOT));
            p.device().save(o);
            p.save(o);
        }
        var ends = out.childrenList("joints");
        for (Joint j : joints) {
            ValueOutput o = ends.addChild();
            o.putInt("slot", j.slot);
            o.putString("type", j.type.id);
            j.save(o);
        }
    }

    @Override protected void loadAdditional(NBTTagCompound tag, HolderLookup.Provider registries) {
        ValueInput in = ValueInput.of(tag, registries);
        super.loadAdditional(tag, registries);
        Saves.read(in, this, () -> read(in));
    }

    private void read(ValueInput in) {
        boolean client = world != null && world.isRemote;
        strands = new ArrayList<>(in.read("strands", Saves.list(Strand.CODEC)).orElse(List.of()));
        seats = in.getIntOr("seats", 0);
        cover = in.read("cover", GameCodecs.STATE).orElse(null);
        coverData = in.read("cover_data", GameCodecs.TAG).orElse(null);
        rebuildCoverModel();
        lostCover = cover == null ? in.read("cover", ExtraCodecs.converter(NbtOps.INSTANCE)).orElse(null) : null;
        frame = cover != null || lostCover != null || in.getBooleanOr("frame", false);
        conduit = in.getBooleanOr("conduit", false);
        Map<Side, CablePart> old = parts, loaded = new EnumMap<>(Side.class);
        for (Side side : Side.ALL) {
            String name = side.name().toLowerCase(java.util.Locale.ROOT);
            in.child("part_" + name).ifPresent(i -> {
                PartKind kind = PartKind.byId(i.getStringOr("kind", ""));
                if (kind == null) return;
                CablePart known = old.get(side);
                CablePart p = known != null && known.kind == kind ? known : kind.make().apply(this, side);
                p.loadLook(i);
                if (!client) in.child("data_" + name).ifPresent(d -> { p.device().load(d); p.load(d); });
                loaded.put(side, p);
            });
        }
        parts = loaded;
        List<Joint> had = List.copyOf(joints);
        joints.clear();
        if (!client) for (ValueInput i : in.childrenListOrEmpty("joints")) {
            int slot = i.getIntOr("slot", Joint.SLOTS);
            CableType type = RunInfo.type(i.getStringOr("type", CableType.POWER.id));
            // A joint of a cable this version does not have. Its runs are gone with it.
            if (type == null) continue;
            Joint j = had.stream().filter(k -> k.slot == slot && k.type == type).findFirst().orElseGet(() -> new Joint(this, slot, type));
            j.load(i);
            joints.add(j);
        }
        was = BlockPos.fromLong(in.getLongOr("at", getPos().toLong()));
        travelled = !was.equals(getPos());
        if (!client) owner = in.read("owner", UUIDUtil.CODEC).orElse(null);
        boxes.changed();
        shape = null;
        if (client) world.notifyBlockUpdate(getPos(), getBlockState(), getBlockState(), 8);
    }

    @Override public NBTTagCompound getUpdateTag(HolderLookup.Provider registries) {
        var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
        saveLook(out);
        return out.buildResult();
    }
}
