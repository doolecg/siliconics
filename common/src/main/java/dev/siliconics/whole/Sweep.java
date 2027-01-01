package dev.siliconics.whole;

import dev.siliconics.core.Maths;
import java.util.function.IntConsumer;

/** Changes the lamps of a large model one after another: from the first to the last as they come on, and back as they go out. */
public final class Sweep {
    /** How many steps there are, one each tick. */
    public static final int STEPS = 30;

    private int step = STEPS;
    private boolean back;

    /** Starts again from the first step, or from the last one for lamps that go out. */
    public void start(Glow to) {
        step = 0;
        back = to == Glow.OFF;
    }
    /** @param show changes the lamps of the step it is given */
    public void tick(IntConsumer show) {
        if (step >= STEPS) return;
        show.accept(back ? STEPS - 1 - step : step);
        step++;
    }
    public boolean busy() { return step < STEPS; }
    /** The step for a share of the way from 0 to 1. */
    public static int step(double share) { return Maths.clamp((int) (share * STEPS), 0, STEPS - 1); }
}
