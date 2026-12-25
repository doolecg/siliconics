package dev.siliconics.core.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.siliconics.core.sound.Hums.Wish;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class HumsTest {
    private static Wish<String> wish(String key, double distance) { return new Wish<>(key, distance, 16); }

    @Test void nearestFirstAndNoMoreThanAllowed() {
        List<Wish<String>> wishes = new ArrayList<>();
        for (int i = 12; i > 0; i--) wishes.add(wish("at" + i, i));
        assertEquals(List.of("at1", "at2", "at3", "at4", "at5", "at6", "at7", "at8"), Hums.nearest(wishes, 8, k -> k));
    }

    @Test void farBlocksStaySilent() {
        assertEquals(List.of("near"), Hums.nearest(List.of(wish("far", 17), wish("near", 3), new Wish<>("small", 9, 8)), 8, k -> k));
    }

    @Test void noLoopsWhenNoneAreAllowed() { assertEquals(List.of(), Hums.nearest(List.of(wish("a", 1)), 0, k -> k)); }

    @Test void manyBlocksOfOneKindAreOneSound() {
        List<Wish<String>> wishes = List.of(wish("fan3", 3), wish("fan1", 1), wish("drive1", 4), wish("fan2", 2), wish("drive2", 5), wish("pump1", 9));
        assertEquals(List.of("fan1", "drive1", "pump1"), Hums.nearest(wishes, 8, k -> k.substring(0, 1)));
        assertEquals(List.of("fan1", "drive1"), Hums.nearest(wishes, 2, k -> k.substring(0, 1)));
    }

    @Test void whatPlaysGoesOnBesideOneAsNear() {
        assertEquals(List.of("a playing"), Hums.nearest(List.of(wish("a playing", 3), wish("a new", 3)), 8, k -> k.substring(0, 1)));
        assertEquals(List.of("a new"), Hums.nearest(List.of(wish("a playing", 3), wish("a new", 2)), 8, k -> k.substring(0, 1)));
    }

    @Test void aLoopGlidesToTheNextBlock() {
        double at = 0;
        for (int tick = 0; tick < 10; tick++) {
            double next = Hums.glide(at, 8);
            assertTrue(next > at && next <= 8, "went from " + at + " to " + next);
            at = next;
        }
        assertTrue(at > 7, "only at " + at + " after half a second");
        for (int tick = 0; tick < 40; tick++) at = Hums.glide(at, 8);
        assertEquals(8, at);
        assertEquals(500, Hums.glide(0, 500));
    }

    @Test void driftStaysSmallAndDiffersBetweenBlocks() {
        for (long seed = 0; seed < 50; seed++) {
            for (long tick = 0; tick < 20_000; tick += 97) {
                float volume = Hums.swell(seed, tick), pitch = Hums.wobble(seed, tick);
                assertTrue(volume >= 0.7f && volume <= 1f, "volume " + volume);
                assertTrue(pitch > 0.95f && pitch < 1.05f, "pitch " + pitch);
            }
            assertNotEquals(Hums.wobble(seed, 0), Hums.wobble(seed + 1, 0));
            assertNotEquals(Hums.swell(seed, 0), Hums.swell(seed + 1, 0));
        }
    }

    @Test void driftMovesSlowly() {
        for (long tick = 0; tick < 5_000; tick++) {
            assertEquals(Hums.swell(7, tick), Hums.swell(7, tick + 1), 0.01f);
            assertEquals(Hums.wobble(7, tick), Hums.wobble(7, tick + 1), 0.001f);
        }
    }

    @Test void smallSoundsComeSixToFortySecondsApart() {
        assertEquals(120, Hums.gap(0));
        assertEquals(800, Hums.gap(1));
        assertEquals(800, Hums.gap(5));
        assertEquals(460, Hums.gap(0.5));
    }

    @Test void fadesWithoutOvershooting() {
        assertEquals(0.1f, Hums.fade(0, 1, 0.1f));
        assertEquals(1f, Hums.fade(0.95f, 1, 0.1f));
        assertEquals(0f, Hums.fade(0.05f, 0, 0.1f));
    }

    @Test void busierIsLouderAndHigher() {
        assertEquals(true, Hums.volume(1) > Hums.volume(0));
        assertEquals(true, Hums.pitch(1) > Hums.pitch(0));
        assertEquals(Hums.volume(1), Hums.volume(7));
    }

    @Test void loadIsSentOnlyWhenItMovesClearly() {
        assertEquals(0, Hums.step(0, 0.15));
        assertEquals(1, Hums.step(0, 0.25));
        assertEquals(1, Hums.step(1, 0.4));
        assertEquals(2, Hums.step(1, 0.45));
        assertEquals(4, Hums.step(0, 1));
    }
}
