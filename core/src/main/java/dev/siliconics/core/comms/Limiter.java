package dev.siliconics.core.comms;

import java.util.HashMap;
import java.util.Map;

/** Lets each sender send so often a minute. What was not used comes back bit by bit, so a burst is fine and a steady stream is slowed. */
public final class Limiter<K> {
    private static final double MINUTE = 1_200;
    private record Left(double sends, long at) {}

    private final Map<K, Left> senders = new HashMap<>();
    private long swept;

    /** @param now in ticks */
    public boolean take(K sender, int perMinute, long now) {
        double left = left(senders.get(sender), perMinute, now);
        // A little under one, for the parts of a send that add up to a whole one.
        if (left < 1 - 1e-6) return false;
        senders.put(sender, new Left(left - 1, now));
        if (now - swept >= MINUTE || now < swept) {
            swept = now;
            senders.values().removeIf(l -> now - l.at >= MINUTE);
        }
        return true;
    }

    private static double left(Left had, int perMinute, long now) {
        return had == null || now < had.at ? perMinute : Math.min(perMinute, had.sends + (now - had.at) * perMinute / MINUTE);
    }
}
