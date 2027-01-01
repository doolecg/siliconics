package dev.siliconics.core.cron;

import dev.siliconics.core.Maths;

/** The clock of a world, in ticks. A day begins at midnight, and tick 0 is six in the morning of the first day. */
public final class Clock {
    public static final int HOUR = 1_000, DAY = 24 * HOUR, WEEK_DAYS = 7;
    private static final int DAWN = 6 * HOUR;

    private Clock() {}

    /** @param day counted from 1 */
    public record Moment(long day, int hour, int minute) {
        public long week() { return (day - 1) / WEEK_DAYS + 1; }
        /** 1 to 7. */
        public int dayOfWeek() { return (int) ((day - 1) % WEEK_DAYS) + 1; }
    }

    public static Moment at(long tick) {
        int in = (int) Math.floorMod(tick + DAWN, (long) DAY);
        return new Moment(Math.floorDiv(tick + DAWN, (long) DAY) + 1, in / HOUR, in % HOUR * 60 / HOUR);
    }

    /** The first tick of a time on the first day. A minute is a little under 17 ticks. */
    public static long tick(int hour, int minute) { return hour * HOUR + Maths.ceilDiv(minute * HOUR, 60) - DAWN; }

    /** The first tick after this one that lies a whole number of periods from {@code first}. */
    public static long next(long after, long first, long period) { return first + (Math.floorDiv(after - first, period) + 1) * period; }
}
