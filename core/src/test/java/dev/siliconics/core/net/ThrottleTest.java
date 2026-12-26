package dev.siliconics.core.net;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/** A link at its limit slows things down and never stops them. */
class ThrottleTest {
    private static Path link(int id, double gb) { return new Path(List.of(new Hop(List.of(id), gb, 1, 2)), gb); }

    @Test void fullLinkDeliversEverythingInTime() {
        LinkMeter meter = new LinkMeter();
        Path path = link(1, 1);
        long left = 10_000, ticks = 0;
        for (; left > 0 && ticks < 100_000; ticks++) {
            long can = meter.allow(path, left, ticks);
            meter.use(path, can, ticks);
            left -= can;
        }
        System.out.printf("10,000 items over 1 Gb in %d ticks%n", ticks);
        assertEquals(0, left);
        // 16 items a tick, less what the link saved up before the first tick.
        assertTrue(ticks >= 600 && ticks <= 626, ticks + " ticks");
    }

    /** Two cards on one busy link: the one asked first must not take it all, tick after tick. */
    @Test void busyLinkIsShared() {
        LinkMeter meter = new LinkMeter();
        Path path = link(1, 1);
        long first = 0, second = 0;
        for (long tick = 0; tick < 1_000; tick++) {
            long a = meter.allow(path, 1_000_000, tick);
            meter.use(path, a, tick);
            first += a;
            long b = meter.allow(path, 1_000_000, tick);
            meter.use(path, b, tick);
            second += b;
        }
        System.out.printf("first card %d, second card %d%n", first, second);
        assertTrue(second > 0, "the second card never moved anything");
    }

    /** The map's graph: a link run flat out and then left idle shows both, oldest first, always the same width. */
    @Test void historyShowsBusyThenIdle() {
        LinkMeter meter = new LinkMeter();
        Path path = link(1, 1);
        long end = 20L * LinkMeter.STEP;
        for (long tick = 0; tick < end; tick++) {
            boolean busy = tick < 10L * LinkMeter.STEP;
            long can = busy ? meter.allow(path, Long.MAX_VALUE / 4, tick) : 0;
            if (can > 0) meter.use(path, can, tick);
        }
        List<Double> history = meter.history(1, end);
        assertEquals(LinkMeter.HISTORY, history.size());
        int before = LinkMeter.HISTORY - 20;
        for (int i = 0; i < before; i++) assertEquals(0, history.get(i), 1e-9, "step " + i + " came before the link was used");
        for (int i = before; i < before + 10; i++) assertTrue(history.get(i) > 0.95, "step " + i + " was busy: " + history.get(i));
        for (int i = before + 10; i < LinkMeter.HISTORY; i++) assertEquals(0, history.get(i), 1e-9, "step " + i + " was idle");
        assertEquals(LinkMeter.HISTORY, meter.history(99, end).size(), "a link never used still has a full graph");
    }

    @Test void fibreCarriesATopPack() {
        LinkMeter meter = new LinkMeter();
        Path path = link(1, 100);
        long moved = 0;
        for (long tick = 0; tick < 20; tick++) {
            long can = meter.allow(path, Long.MAX_VALUE / 4, tick);
            meter.use(path, can, tick);
            moved += can;
        }
        System.out.printf("100 Gb fibre, one second: %,d items%n", moved);
        assertTrue(moved >= 32_000);
    }
}
