package dev.siliconics.quantum;

import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.Cell;
import dev.siliconics.core.clean.BlockRole;
import dev.siliconics.core.clean.CleanSettings;
import dev.siliconics.core.clean.Cleanliness;
import dev.siliconics.core.clean.Conditions;
import dev.siliconics.core.clean.RoomCheck;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import dev.siliconics.world.Milestones;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import org.jspecify.annotations.Nullable;

/** Sits in the middle of a ceiling, finds the room below it and keeps count of how clean that room is. */
public final class CleanController extends MachineEntity implements MenuProvider, Faces.Energy, Audible {
    private static final int SECOND = 20, OUTLINE_TICKS = 200, OUTLINE_COLOUR = 0xE0605A;

    private final Buffer energy = new Buffer(200_000, this::setChanged);
    private final PowerFeed feed = new PowerFeed(this, "block.siliconics.clean_controller", energy, () -> draw() * 2) {
        @Override public boolean open(ServerPlayer player) { return CleanController.this.open(player); }
    };

    private double cleanliness;
    private @Nullable RoomCheck check;
    /** Outer sizes of the last whole room, or 0 if there never was one. It is kept while a wall is missing. */
    private int width, height, depth, filters;
    private boolean powered;

    private boolean changed = true;
    private int wait, age;
    private @Nullable Map<Cell, BlockRole> reading;
    private int read;
    private boolean unloaded, missingFromRoom, unverified;

    private @Nullable UUID viewer;
    private int outline;

    public CleanController(BlockPos pos, BlockState state) { super(Quantum.CONTROLLER.entity().get(), pos, state); }

    public int cleanliness() { return (int) cleanliness; }
    @Override public void hum(Audible.Voices out) {
        if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.CLEANROOM_LOOP, 0.5);
    }
    /** Sets how clean the room is, from 0 to 100. */
    public void cleanliness(double value) { cleanliness = Math.max(0, Math.min(100, value)); setChanged(); }
    boolean clean() { return !unverified && Cleanliness.clean(cleanliness, Quantum.cleanSettings()) && roomLoaded(); }
    public boolean powered() { return powered; }
    /** What the last check of the room found, or null before the first one has finished. */
    public @Nullable RoomCheck check() { return check; }

    /** Whether a position is inside the walls of the room. */
    boolean inside(BlockPos p) {
        BlockPos c = getBlockPos();
        return width > 0 && Math.abs(p.getX() - c.getX()) < width / 2 && Math.abs(p.getZ() - c.getZ()) < depth / 2
                && p.getY() < c.getY() && p.getY() > c.getY() - height + 1;
    }

    private boolean roomLoaded() {
        if (width <= 0 || depth <= 0 || level == null) return false;
        BlockPos c = getBlockPos();
        int halfWidth = width / 2, halfDepth = depth / 2;
        if (((c.getX() - halfWidth) >> 4) == ((c.getX() + halfWidth) >> 4)
                && ((c.getZ() - halfDepth) >> 4) == ((c.getZ() + halfDepth) >> 4)) return true;
        for (int x = -1; x <= 1; x += 2) for (int z = -1; z <= 1; z += 2) {
            if (!level.isLoaded(c.offset(x * halfWidth, 0, z * halfDepth))) return false;
        }
        return true;
    }

    void blockChanged(BlockPos p) {
        int side = Quantum.cleanSettings().maxSide();
        BlockPos c = getBlockPos();
        if (Math.abs(p.getX() - c.getX()) <= side / 2 && Math.abs(p.getZ() - c.getZ()) <= side / 2 && p.getY() <= c.getY() && p.getY() > c.getY() - side) changed = true;
    }

    private long draw() { return PowerFeed.fe(Quantum.CONTROLLER_WATTS.get() + filters * Quantum.FILTER_WATTS.get()); }

    @Override public void serverTick(ServerLevel level) {
        powered = PowerFeed.use(energy, draw());
        scan(level);
        boolean verified = !unverified && roomLoaded();
        if (++age % SECOND == 0 && check != null && verified) {
            boolean before = clean();
            cleanliness = Cleanliness.step(cleanliness, 1, conditions(level, check), Quantum.cleanSettings());
            if (!before && clean()) Milestones.reached(level.getServer(), owner(), Milestones.CLEAN_ROOM);
            setChanged();
        }
        MachineBlock.lit(this, powered && verified && check instanceof RoomCheck.Formed);
        if (outline > 0 && outline-- % 10 == 0) drawOutline(level);
    }

    private Conditions conditions(ServerLevel level, RoomCheck found) {
        boolean openSeal = found instanceof RoomCheck.Fault f && f.reason().breaksSeal();
        boolean dirty = found instanceof RoomCheck.Fault f && !f.reason().breaksSeal();
        return new Conditions(powered, openSeal, unsuited(level), dirty);
    }

    /** Players inside without all four pieces of the suit. */
    int unsuited(ServerLevel level) {
        int n = 0;
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || !inside(p.blockPosition())) continue;
            if (!(p.getItemBySlot(EquipmentSlot.HEAD).is(Quantum.SUIT_HELMET.get()) && p.getItemBySlot(EquipmentSlot.CHEST).is(Quantum.SUIT_CHESTPLATE.get())
                    && p.getItemBySlot(EquipmentSlot.LEGS).is(Quantum.SUIT_LEGGINGS.get()) && p.getItemBySlot(EquipmentSlot.FEET).is(Quantum.SUIT_BOOTS.get()))) n++;
        }
        return n;
    }

    /** Reads part of the space below, and judges the room once all of it has been read. */
    private void scan(ServerLevel level) {
        CleanSettings settings = Quantum.cleanSettings();
        int side = settings.maxSide(), total = side * side * side;
        if (reading == null) {
            if (!changed && --wait > 0) return;
            changed = false;
            reading = new HashMap<>(total * 2);
            read = 0;
            unloaded = false;
            missingFromRoom = false;
        }
        BlockPos corner = getBlockPos().offset(-(side / 2), 1 - side, -(side / 2));
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int n = Quantum.BLOCKS_PER_TICK.get(); n > 0 && read < total; n--, read++) {
            at.setWithOffset(corner, read % side, read / (side * side), read / side % side);
            // Below the floor of the world is empty, not unloaded: a room built on the lowest layers can still be judged.
            if (level.isOutsideBuildHeight(at)) continue;
            if (level.isLoaded(at)) reading.put(CleanRooms.cell(at), CleanRooms.role(level.getBlockState(at)));
            else {
                unloaded = true;
                BlockPos c = getBlockPos();
                missingFromRoom |= width > 0 && Math.abs(at.getX() - c.getX()) <= width / 2
                        && Math.abs(at.getZ() - c.getZ()) <= depth / 2 && at.getY() > c.getY() - height;
            }
        }
        if (read < total) return;
        Map<Cell, BlockRole> blocks = reading;
        reading = null;
        wait = Quantum.CHECK_TICKS.get();
        RoomCheck found = RoomCheck.of(c -> blocks.getOrDefault(c, BlockRole.AIR), CleanRooms.cell(getBlockPos()), settings);
        // A missing chunk only matters if it prevents checking the room itself.
        unverified = unloaded && (missingFromRoom || width == 0) && !(found instanceof RoomCheck.Formed);
        if (unverified) return;
        check = found;
        if (found instanceof RoomCheck.Formed f) {
            width = f.width(); height = f.height(); depth = f.depth();
            filters = filters(blocks);
        }
        setChanged();
    }

    private int filters(Map<Cell, BlockRole> blocks) {
        BlockPos c = getBlockPos();
        int n = 0;
        for (var e : blocks.entrySet()) {
            Cell at = e.getKey();
            if (e.getValue() == BlockRole.FILTER && Math.abs(at.x() - c.getX()) <= width / 2 && Math.abs(at.z() - c.getZ()) <= depth / 2 && at.y() > c.getY() - height) n++;
        }
        return n;
    }

    /** Shows the edges of the block at fault to a player for a while. Does nothing if nothing is wrong. */
    public void outline(ServerPlayer player) {
        if (!(check instanceof RoomCheck.Fault)) return;
        viewer = player.getUUID();
        outline = OUTLINE_TICKS;
    }

    private void drawOutline(ServerLevel level) {
        if (viewer == null || !(check instanceof RoomCheck.Fault f) || !(level.getPlayerByUUID(viewer) instanceof ServerPlayer to)) return;
        DustParticleOptions dust = new DustParticleOptions(net.minecraft.world.phys.Vec3.fromRGB24(OUTLINE_COLOUR).toVector3f(), 0.7f);
        for (int axis = 0; axis < 3; axis++) for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) for (int step = 0; step <= 4; step++) {
            double[] p = new double[3];
            p[axis] = step / 4.0;
            p[(axis + 1) % 3] = a;
            p[(axis + 2) % 3] = b;
            level.sendParticles(to, dust, true, f.at().x() + p[0], f.at().y() + p[1], f.at().z() + p[2], 1, 0, 0, 0, 0);
        }
    }

    @Override protected NetDevice device() { return feed; }
    @Override public EnergyPort energyAt(@Nullable Direction side) { return energy.intake(); }

    @Override public void setLevel(Level level) { super.setLevel(level); if (!level.isClientSide()) CleanRooms.add(this); }
    @Override public void setRemoved() { if (level != null && !level.isClientSide()) CleanRooms.remove(this); super.setRemoved(); }
    @Override public void clearRemoved() { super.clearRemoved(); if (level != null && !level.isClientSide()) CleanRooms.add(this); }

    @Override protected void save(ValueOutput out) {
        energy.save(out);
        out.putDouble("cleanliness", cleanliness);
        out.putInt("width", width);
        out.putInt("height", height);
        out.putInt("depth", depth);
        out.putInt("filters", filters);
    }
    @Override protected void load(ValueInput in) {
        energy.load(in);
        cleanliness = in.getDoubleOr("cleanliness", 0);
        width = in.getIntOr("width", 0);
        height = in.getIntOr("height", 0);
        depth = in.getIntOr("depth", 0);
        filters = in.getIntOr("filters", 0);
        unverified = true;
    }

    @Override public Component getDisplayName() { return feed.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new ControllerMenu(id, inventory, this); }
}
