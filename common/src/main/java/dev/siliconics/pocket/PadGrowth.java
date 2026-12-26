package dev.siliconics.pocket;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * Makes plants on a pad grow faster. They get more of the turns the game gives by chance, so light, water, room and the
 * protection of other mods all still count.
 */
public final class PadGrowth {
    private PadGrowth() {}

    /** Blocks in a section, one of which the game picks for each random tick. */
    private static final int SECTION = 16 * 16 * 16;

    /** Extra turns for one plant at each look, without modules. */
    public static double turns(int qubits, int randomTickSpeed) {
        return (double) qubits / Pockets.PAD_QUBITS_PER_GROWTH.get() * randomTickSpeed * WorldLoader.LOOK_EVERY / SECTION;
    }
    /** How many times faster than anywhere else a plant grows. */
    public static double times(int qubits, double speed) { return 1 + (double) qubits / Pockets.PAD_QUBITS_PER_GROWTH.get() * speed; }

    /** Call at every look with a whole pad. */
    static WorldLoader.Status run(WorldLoader loader, ServerLevel level, Pad pad) {
        List<BlockPos> growing = new ArrayList<>();
        boolean any = false;
        for (BlockPos at : Mover.box(pad.low(), pad.space(Pockets.MAX_HEIGHT.get()))) {
            BlockState s = level.getBlockState(at);
            if (!s.is(Pockets.GROWS)) continue;
            any = true;
            if (s.isRandomlyTicking()) growing.add(at.immutable());
        }
        if (!any) return WorldLoader.Status.NO_PLANTS;
        if (growing.isEmpty()) return WorldLoader.Status.RIPE;
        int qubits = Disks.qubits(loader.disk());
        if (!loader.borrow(qubits)) return WorldLoader.Status.NO_QUBITS;
        long each = loader.upgrades().cost(Pockets.GROWTH_FE.get());
        if (loader.energy().stored() < each) return WorldLoader.Status.CHARGING;
        double turns = turns(qubits, level.getGameRules().get(GameRules.RANDOM_TICK_SPEED)) * loader.upgrades().speed();
        for (BlockPos at : growing) {
            int n = (int) turns + (level.getRandom().nextDouble() < turns - (int) turns ? 1 : 0);
            for (; n > 0; n--) {
                // The turn before may have made a tree of it, or ripened it.
                BlockState s = level.getBlockState(at);
                if (!s.is(Pockets.GROWS) || !s.isRandomlyTicking()) break;
                if (loader.energy().stored() < each) return WorldLoader.Status.CHARGING;
                loader.energy().extract(each, true);
                s.randomTick(level, at, level.getRandom());
            }
        }
        return WorldLoader.Status.GROWING;
    }
}
