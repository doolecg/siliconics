package dev.siliconics.forge;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

/**
 * Blocks whose sides offer something else than before. Pipes of this time look again when the block next to them says it changed.
 * That is said once for each block at the end of the tick, since many changes come together and some while a chunk is still loading.
 */
final class FaceChanges {
    private FaceChanges() {}
    private record At(WorldServer level, BlockPos pos) {}
    private static final Set<At> WAITING = new LinkedHashSet<>();

    static void add(WorldServer level, BlockPos pos) { WAITING.add(new At(level, pos.toImmutable())); }
    static void clear() { WAITING.clear(); }

    static void tell() {
        if (WAITING.isEmpty()) return;
        // Whoever is told may change again, which then waits for the next tick.
        List<At> now = new ArrayList<>(WAITING);
        WAITING.clear();
        for (At at : now) if (at.level.isBlockLoaded(at.pos)) at.level.notifyNeighborsOfStateChange(at.pos, at.level.getBlockState(at.pos).getBlock(), false);
    }
}
