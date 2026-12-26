package dev.siliconics.block;

import dev.siliconics.Keys;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Platform;
import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * What a machine does with items at each of its sides. A side that is left alone is open to pipes, hoppers and cards. One that is
 * set also works by itself: it takes what the machine can use out of the block there, or puts what it has made into it.
 */
public final class Sides {
    /** In the order that clicks go through them. */
    public enum Mode {
        NONE, IN, OUT, BOTH;
        public boolean in() { return this == IN || this == BOTH; }
        public boolean out() { return this == OUT || this == BOTH; }
    }

    /** The sides as someone in front of the machine calls them, so that they turn with it. */
    public enum Face {
        TOP, LEFT, FRONT, RIGHT, BACK, BOTTOM;
        public Direction of(Direction facing) {
            return switch (this) { case TOP -> Direction.UP; case BOTTOM -> Direction.DOWN; case FRONT -> facing; case BACK -> facing.getOpposite(); case LEFT -> facing.getClockWise(); case RIGHT -> facing.getCounterClockWise(); };
        }
    }

    /** As often as a hopper. */
    private static final int EVERY = 8;

    private final MachineEntity host;
    private final Mode[] modes = new Mode[Face.values().length];
    private final Platform.@Nullable Neighbour[] there = new Platform.Neighbour[modes.length];

    public Sides(MachineEntity host) {
        this.host = host;
        Arrays.fill(modes, Mode.NONE);
    }

    private Direction facing() { return host.getBlockState().getValue(MachineBlock.FACING); }

    public Mode mode(Face face) { return modes[face.ordinal()]; }
    /** What is set for a side of the block in the world. Without a side everything goes, as for a pipe that names none. */
    private Mode mode(@Nullable Direction side) {
        if (side != null) for (Face f : Face.values()) if (f.of(facing()) == side) return mode(f);
        return Mode.NONE;
    }
    public void set(Face face, Mode mode) {
        modes[face.ordinal()] = mode;
        host.setChanged();
    }
    /** The next mode of a side, or the one before it. */
    public void turn(Face face, boolean back) {
        Mode[] all = Mode.values();
        set(face, all[Math.floorMod(mode(face).ordinal() + (back ? -1 : 1), all.length)]);
    }
    public void reset() {
        Arrays.fill(modes, Mode.NONE);
        host.setChanged();
    }

    /** Whether pipes and hoppers may put things in at this side, and whether they may take them out. */
    public boolean opensIn(@Nullable Direction side) { return mode(side) != Mode.OUT; }
    public boolean opensOut(Direction side) { return mode(side) != Mode.IN; }

    /** Two bits for each side, to send them to a screen. */
    public int packed() {
        int out = 0;
        for (int i = 0; i < modes.length; i++) out |= modes[i].ordinal() << 2 * i;
        return out;
    }
    public static Mode unpack(int packed, Face face) { return Mode.values()[packed >> 2 * face.ordinal() & 3]; }

    /** Call each tick. Moves items at the sides that are set. */
    public void work(ServerLevel level, WorldlyContainer box) {
        if ((level.getGameTime() + host.getBlockPos().asLong()) % EVERY != 0) return;
        for (Face face : Face.values()) {
            Mode mode = mode(face);
            if (mode == Mode.NONE) continue;
            Direction side = face.of(facing());
            BlockPos next = host.getBlockPos().relative(side);
            if (!level.isLoaded(next)) continue;
            Platform.Neighbour at = there[side.ordinal()];
            if (at == null) at = there[side.ordinal()] = Platform.GET.neighbour(level, next, side.getOpposite());
            ResourcePort items = at.items();
            if (items == null) continue;
            Keys keys = Keys.in(level.registryAccess());
            // Out first, so that a chest that gives and takes does not hand the same thing back at once.
            if (mode.out()) push(keys, box, side, items);
            if (mode.in()) pull(keys, box, side, items);
        }
    }

    private static void push(Keys keys, WorldlyContainer box, Direction side, ResourcePort to) {
        for (int slot : box.getSlotsForFace(side)) {
            ItemStack made = box.getItem(slot);
            if (made.isEmpty() || !box.canTakeItemThroughFace(slot, made, side)) continue;
            ResKey key = keys.of(made);
            long moved = key == null ? 0 : to.insert(key, made.getCount(), true);
            if (moved > 0) box.removeItem(slot, (int) moved);
        }
    }

    private static void pull(Keys keys, WorldlyContainer box, Direction side, ResourcePort from) {
        List<ResAmount> offered = null;
        for (int slot : box.getSlotsForFace(side)) {
            ItemStack has = box.getItem(slot);
            if (!has.isEmpty() && has.getCount() >= Math.min(has.getMaxStackSize(), box.getMaxStackSize())) continue;
            if (offered == null) {
                List<ResAmount> all = offered = new ArrayList<>();
                from.each((key, n) -> { if (key.kind() == ResKey.Kind.ITEM && n > 0) all.add(new ResAmount(key, n)); });
            }
            for (ResAmount offer : offered) {
                ItemStack one = keys.stack(offer.key(), 1);
                if (one.isEmpty() || !has.isEmpty() && !ItemStack.isSameItemSameComponents(has, one) || !box.canPlaceItemThroughFace(slot, one, side)) continue;
                int room = Math.min(one.getMaxStackSize(), box.getMaxStackSize()) - has.getCount();
                long got = from.extract(offer.key(), Math.min(room, offer.amount()), true);
                if (got <= 0) continue;
                box.setItem(slot, one.copyWithCount(has.getCount() + (int) got));
                break;
            }
        }
    }

    void save(ValueOutput out) { if (packed() != 0) out.putInt("sides", packed()); }
    void load(ValueInput in) {
        int packed = in.getIntOr("sides", 0);
        for (Face f : Face.values()) modes[f.ordinal()] = unpack(packed, f);
        Arrays.fill(there, null);
        // Machines used to have one side to push things out at.
        in.read("eject", Direction.CODEC).ifPresent(old -> { for (Face f : Face.values()) if (f.of(facing()) == old) modes[f.ordinal()] = Mode.OUT; });
    }
}
