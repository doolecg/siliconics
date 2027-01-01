package dev.siliconics.core.net;

import dev.siliconics.core.Seq;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MapLayoutTest {
    private static final List<long[]> LINKS = List.of(new long[] {1, 2}, new long[] {1, 3}, new long[] {2, 4}, new long[] {2, 5}, new long[] {4, 5});

    @Test void childrenHangUnderTheirParentAndNothingOverlaps() {
        Map<Long, MapLayout.Point> at = MapLayout.of(List.of(1L, 2L, 3L, 4L, 5L), LINKS, 1);
        assertEquals(0, at.get(1L).row());
        assertEquals(1, at.get(2L).row());
        assertEquals(2, at.get(4L).row());
        assertEquals(5, new HashSet<>(at.values()).size());
        assertTrue(at.get(2L).column() < at.get(3L).column());
    }

    @Test void orderOfInputDoesNotMoveDevices() {
        var one = MapLayout.of(List.of(1L, 2L, 3L, 4L, 5L), LINKS, 1);
        var two = MapLayout.of(List.of(5L, 3L, 1L, 4L, 2L), Seq.reversed(LINKS), 1);
        assertEquals(one, two);
    }

    @Test void devicesWithNoLinkStillGetAPlace() {
        var at = MapLayout.of(List.of(1L, 9L), List.of(), 1);
        assertEquals(2, new HashSet<>(at.values()).size());
    }
}
