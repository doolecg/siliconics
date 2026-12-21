package dev.siliconics.core.security;

/** Times are in seconds; {@code slowFactor} is the fraction of speed a slowed network keeps. */
public record HackSettings(boolean enabled, int baseSeconds, int secondsPerTier, int takeIntervalSeconds,
        int slowSeconds, int slowWaitSeconds, double slowFactor, boolean onlyWhileDefenderOnline) {

    public static final HackSettings DEFAULT = new HackSettings(false, 30, 30, 10, 60, 600, 0.5, true);

    public HackSettings withEnabled(boolean on) {
        return new HackSettings(on, baseSeconds, secondsPerTier, takeIntervalSeconds, slowSeconds,
                slowWaitSeconds, slowFactor, onlyWhileDefenderOnline);
    }
}
