package dev.siliconics.core.sensor;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SurveyTest {
    @Test void squareKnowsItsHighest() {
        Survey s = new Survey(0, 0, 1);
        s.add("iron", 1, 10, 2);
        s.add("iron", 3, 40, 0);
        s.add("iron", 4, 60, 0);
        assertEquals(new Survey.Spot(2, 3, 40, 0), s.at("iron", 4, 4));
        assertEquals(3, s.total("iron"));
        assertNull(s.at("iron", 0, 0));
        assertNull(s.at("gold", 4, 4));
    }
    @Test void worksBelowZero() {
        Survey s = new Survey(-3, -3, 1);
        s.add("iron", -64, -50, -17);
        assertEquals(new Survey.Spot(1, -64, -50, -17), s.at("iron", 0, 11));
        s.add("iron", -65, 0, -17);
        s.add("iron", -16, 0, -17);
        assertEquals(1, s.total("iron"));
    }
    @Test void ordersFromTheMiddle() {
        List<int[]> order = new Survey(5, -7, 2).order();
        assertEquals(25, order.size());
        assertArrayEquals(new int[] {5, -7}, order.getFirst());
        Set<List<Integer>> seen = new HashSet<>();
        int last = 0;
        for (int[] c : order) {
            int far = (c[0] - 5) * (c[0] - 5) + (c[1] + 7) * (c[1] + 7);
            assertTrue(far >= last);
            last = far;
            seen.add(List.of(c[0], c[1]));
        }
        assertEquals(25, seen.size());
    }
    private static Survey.Place place(String kind, int minX, int minZ, int maxX, int maxZ) { return new Survey.Place(kind, minX, minZ, maxX, maxZ, (minX + maxX) / 2, 20, (minZ + maxZ) / 2); }

    @Test void placeCoversItsSquares() {
        Survey s = new Survey(0, 0, 1);
        s.add(place("ruin", 0, 0, 7, 3));
        s.add(place("ruin", 0, 0, 7, 3));
        s.add(place("ruin", 500, 0, 507, 3));
        int covered = 0;
        for (int c = 0; c < s.side(); c++) for (int r = 0; r < s.side(); r++) if (s.at("ruin", c, r) != null) covered++;
        assertEquals(2, covered);
        assertEquals(1, s.total("ruin"));
        assertEquals(new Survey.Spot(1, 3, 20, 1), s.at("ruin", 5, 4));
    }
    @Test void savesAndLoads() {
        Survey s = new Survey(-4, 9, 2);
        Random random = new Random(3);
        for (String kind : List.of("iron", "gold", Survey.OPEN)) for (int i = 0; i < 200; i++) s.add(kind, -4 * 16 + random.nextInt(40) - 20, random.nextInt(384) - 64, 9 * 16 + random.nextInt(40) - 20);
        s.add(place("ruin", -70, 140, -60, 150));
        s.read(-4, 9, Survey.Read.DONE);
        s.read(-6, 7, Survey.Read.MISSING);
        Survey back = Survey.load(s.save());
        assertNotNull(back);
        assertEquals(List.of(Survey.OPEN, "gold", "iron", "ruin"), back.kinds());
        assertEquals(2, back.range());
        for (Survey.Read how : Survey.Read.values()) assertEquals(s.count(how), back.count(how));
        assertEquals(Survey.Read.MISSING, back.read(-6, 7));
        for (String kind : s.kinds()) {
            assertEquals(s.total(kind), back.total(kind));
            for (int c = 0; c < s.side(); c++) for (int r = 0; r < s.side(); r++) assertEquals(s.at(kind, c, r), back.at(kind, c, r));
        }
    }
    @Test void badBytesGiveNothing() {
        assertNull(Survey.load(new byte[0]));
        byte[] whole = filled(12).save();
        assertNull(Survey.load(Arrays.copyOf(whole, whole.length / 2)));
    }
    /** Range 8 with this many kinds in every square, at heights as scattered as those of ore. */
    private static Survey filled(int kinds) {
        Survey s = new Survey(0, 0, 8);
        Random random = new Random(5);
        for (int k = 0; k < kinds; k++) for (int c = 0; c < s.side(); c++) for (int r = 0; r < s.side(); r++) {
            for (int n = random.nextInt(4); n >= 0; n--) s.add("kind" + k, -128 + c * 4 + random.nextInt(4), random.nextInt(384) - 64, -128 + r * 4 + random.nextInt(4));
        }
        return s;
    }
    @Test void tooLargeIsNotSaved() { assertNull(filled(60).save()); }
    @Test void usualScanFits() { assertNotNull(filled(12).save()); }
}
