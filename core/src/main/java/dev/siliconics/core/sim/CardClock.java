package dev.siliconics.core.sim;

/** Ticks a card waits before it looks again. */
public final class CardClock {
    private CardClock() { }

    public static int next(int last, boolean moved) { return next(last, moved, SimSettings.DEFAULT); }

    public static int next(int last, boolean moved, SimSettings settings) {
        if (moved) return settings.cardBusyTicks();
        return Math.min(settings.cardIdleTicks(), Math.max(settings.cardBusyTicks(), last) * 2);
    }
}
