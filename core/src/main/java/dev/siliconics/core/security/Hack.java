package dev.siliconics.core.security;

import java.util.Optional;

/**
 * One intrusion, as an immutable value. All times are game ticks, 20 to a second, supplied by the caller,
 * who calls {@link #update} before relying on what the hack allows. {@code activeAt} is when it connects,
 * {@code nextTake} the earliest next theft, and {@code endedAt} is meaningful only once it has ended.
 * "Defender" means the owner or a member of the owner's team.
 */
public record Hack(Goal goal, Phase phase, long activeAt, long nextTake, long endedAt) {

    public enum Goal { VIEW, TAKE, SLOW }

    public enum Phase { CONNECTING, ACTIVE, ENDED }

    private static final long TICKS_PER_SECOND = 20;

    /**
     * Empty when hacking is off, no defender is online where one must be, or a slow is asked for before
     * {@code slowReadyAt}, the time the last one's {@link #readyAgainAt} gave.
     */
    public static Optional<Hack> start(Goal goal, int firewallTier, long now, boolean defenderOnline,
            long slowReadyAt, HackSettings settings) {
        if (!permitted(defenderOnline, settings) || goal == Goal.SLOW && now < slowReadyAt) return Optional.empty();
        long activeAt = now + (settings.baseSeconds() + (long) firewallTier * settings.secondsPerTier())
                * TICKS_PER_SECOND;
        return Optional.of(new Hack(goal, Phase.CONNECTING, activeAt, activeAt, 0));
    }

    /** {@code linked} is false once the cable is cut, the kit pulled or the hacker out of range. */
    public Hack update(long now, boolean linked, boolean defenderOnline, HackSettings settings) {
        if (phase == Phase.ENDED) return this;
        long slowEnd = activeAt + settings.slowSeconds() * TICKS_PER_SECOND;
        if (goal == Goal.SLOW && now >= slowEnd) return new Hack(goal, Phase.ENDED, activeAt, nextTake, slowEnd);
        if (!linked || !permitted(defenderOnline, settings)) {
            return new Hack(goal, Phase.ENDED, activeAt, nextTake, now);
        }
        if (phase == Phase.CONNECTING && now >= activeAt) return new Hack(goal, Phase.ACTIVE, activeAt, nextTake, 0);
        return this;
    }

    public boolean ended() { return phase == Phase.ENDED; }

    /** Whether the hacker sees what is stored. */
    public boolean canView() { return phase == Phase.ACTIVE && goal != Goal.SLOW; }

    /** The hack after taking one stack now, or empty when nothing may be taken yet. */
    public Optional<Hack> take(long now, HackSettings settings) {
        if (phase != Phase.ACTIVE || goal != Goal.TAKE || now < nextTake) return Optional.empty();
        long next = now + settings.takeIntervalSeconds() * TICKS_PER_SECOND;
        return Optional.of(new Hack(goal, phase, activeAt, next, endedAt));
    }

    /** The fraction of its speed the hacked network keeps. */
    public double speedFactor(HackSettings settings) {
        return phase == Phase.ACTIVE && goal == Goal.SLOW ? settings.slowFactor() : 1;
    }

    /** The earliest tick another slow may start, or zero if this hack imposes no wait. */
    public long readyAgainAt(HackSettings settings) {
        // A hack that ended before it connected never slowed anything.
        if (goal != Goal.SLOW || phase == Phase.CONNECTING || phase == Phase.ENDED && endedAt < activeAt) return 0;
        long end = phase == Phase.ENDED ? endedAt : activeAt + settings.slowSeconds() * TICKS_PER_SECOND;
        return end + settings.slowWaitSeconds() * TICKS_PER_SECOND;
    }

    private static boolean permitted(boolean defenderOnline, HackSettings settings) {
        return settings.enabled() && (defenderOnline || !settings.onlyWhileDefenderOnline());
    }
}
