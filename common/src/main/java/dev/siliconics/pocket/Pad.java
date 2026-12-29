package dev.siliconics.pocket;

import dev.siliconics.mc.States;
import dev.siliconics.platform.Platform;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/**
 * A whole rectangle of quantum plates.
 *
 * @param low the lowest corner of the space over it
 */
record Pad(BlockPos low, int width, int depth) {
    static final int MOST = 16;

    /** A pad, or the end of the translation key that says what is wrong with it. */
    record Found(@Nullable Pad pad, String fault) {}

    private static boolean plate(WorldServer level, BlockPos at) { return level.isBlockLoaded(at) && States.is(level.getBlockState(at), Pockets.PLATE.get()); }

    /** The pad that touches this loader, at the same height or one lower. */
    static Found find(WorldServer level, BlockPos loader) {
        for (int down = 0; down <= 1; down++) for (EnumFacing d : EnumFacing.Plane.HORIZONTAL) {
            BlockPos at = loader.offset(d).down(down);
            if (plate(level, at)) return measure(level, at);
        }
        return new Found(null, "no_pad");
    }

    private static Found measure(WorldServer level, BlockPos start) {
        Set<BlockPos> seen = new HashSet<>(Set.of(start));
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(seen);
        int x0 = start.getX(), x1 = x0, z0 = start.getZ(), z1 = z0;
        while (!todo.isEmpty()) {
            BlockPos at = todo.remove();
            x0 = Math.min(x0, at.getX()); x1 = Math.max(x1, at.getX());
            z0 = Math.min(z0, at.getZ()); z1 = Math.max(z1, at.getZ());
            if (x1 - x0 >= MOST || z1 - z0 >= MOST) return new Found(null, "pad_big");
            for (EnumFacing d : EnumFacing.Plane.HORIZONTAL) {
                BlockPos next = at.offset(d);
                if (plate(level, next) && seen.add(next)) todo.add(next);
            }
        }
        int w = x1 - x0 + 1, d = z1 - z0 + 1;
        return seen.size() == w * d ? new Found(new Pad(new BlockPos(x0, start.getY() + 1, z0), w, d), "") : new Found(null, "pad_holes");
    }

    /** The places round the plates and level with them, corners too, in the order one walks round them. */
    List<BlockPos> ring() {
        List<BlockPos> out = new ArrayList<>();
        for (int x = -1; x < width; x++) out.add(low.add(x, -1, -1));
        for (int z = -1; z < depth; z++) out.add(low.add(width, -1, z));
        for (int x = width; x >= 0; x--) out.add(low.add(x, -1, depth));
        for (int z = depth; z >= 0; z--) out.add(low.add(-1, -1, z));
        return out;
    }
    /** A place in the ring without jump glass, or null. The loader may stand in the ring. */
    @Nullable BlockPos unglazed(WorldServer level, BlockPos loader) {
        for (BlockPos at : ring()) if (!at.equals(loader) && !JumpGlass.is(level, at)) return at;
        return null;
    }

    Vec3i space(int height) { return new Vec3i(width, height, depth); }

    /** Whether protection lets the owner change what stands on the pad. */
    boolean mayBuild(WorldServer level, UUID owner) {
        for (int x : new int[] {0, width - 1}) for (int z : new int[] {0, depth - 1}) if (!Platform.GET.mayBreak(level, low.add(x, -1, z), owner)) return false;
        return true;
    }
}
