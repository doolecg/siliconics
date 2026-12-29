package dev.siliconics.pocket;

import dev.siliconics.mc.States;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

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
    static WorldLoader.Status run(WorldLoader loader, WorldServer level, Pad pad) {
        List<BlockPos> growing = new ArrayList<>();
        boolean any = false;
        for (BlockPos at : Mover.box(pad.low(), pad.space(Pockets.MAX_HEIGHT.get()))) {
            IBlockState s = level.getBlockState(at);
            if (!States.is(s, Pockets.GROWS)) continue;
            any = true;
            if (States.isRandomlyTicking(s)) growing.add(at.toImmutable());
        }
        if (!any) return WorldLoader.Status.NO_PLANTS;
        if (growing.isEmpty()) return WorldLoader.Status.RIPE;
        int qubits = Disks.qubits(loader.disk());
        if (!loader.borrow(qubits)) return WorldLoader.Status.NO_QUBITS;
        long each = loader.upgrades().cost(Pockets.GROWTH_FE.get());
        if (loader.energy().stored() < each) return WorldLoader.Status.CHARGING;
        double turns = turns(qubits, level.getGameRules().getInt("randomTickSpeed")) * loader.upgrades().speed();
        for (BlockPos at : growing) {
            int n = (int) turns + (level.rand.nextDouble() < turns - (int) turns ? 1 : 0);
            for (; n > 0; n--) {
                // The turn before may have made a tree of it, or ripened it.
                IBlockState s = level.getBlockState(at);
                if (!States.is(s, Pockets.GROWS) || !States.isRandomlyTicking(s)) break;
                if (loader.energy().stored() < each) return WorldLoader.Status.CHARGING;
                loader.energy().extract(each, true);
                States.randomTick(s, level, at, level.rand);
            }
        }
        return WorldLoader.Status.GROWING;
    }
}
