package dev.siliconics.core.guide;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class GuideLayoutTest {
    /** Every letter is 1 wide, so that widths are easy to count. */
    private static final Flow.Measure PLAIN = (text, bold) -> text.length();

    private static List<String> lines(List<Span> spans, int width) {
        return Flow.lay(spans, width, 4, PLAIN).stream().map(line -> String.join("|", line.stream().map(Flow.Piece::text).toList())).toList();
    }

    @Test void wrapsAtSpacesAndFollowsTheWindow() {
        List<Span> spans = List.of(Span.text("one two three four", false));
        assertEquals(List.of("one two", "three four"), lines(spans, 10));
        assertEquals(List.of("one two three four"), lines(spans, 40));
    }

    @Test void punctuationStaysWithItsLink() {
        List<Span> spans = List.of(Span.text("see the ", false), Span.page("cables", "cables", false), Span.text(". Now", false));
        assertEquals(List.of("see the", "cables|.", "Now"), lines(spans, 8));
        Flow.Piece stop = Flow.lay(spans, 8, 4, PLAIN).get(1).get(1);
        assertEquals(6, stop.x(), "the full stop follows the link with no gap");
    }

    @Test void aWordTooLongForTheWindowIsCut() {
        assertEquals(List.of("abcde", "fgh"), lines(List.of(Span.text("abcdefgh", false)), 5));
    }

    @Test void iconsTakeRoom() {
        List<List<Flow.Piece>> out = Flow.lay(List.of(Span.text("a ", false), Span.icon("siliconics:hdd"), Span.text(" bbbb", false)), 8, 4, PLAIN);
        assertEquals(2, out.size());
        assertEquals(2, out.get(0).get(1).x());
        assertEquals(4, out.get(0).get(1).width());
    }

    @Test void columnsShareTheWidth() {
        assertArrayEquals(new int[] {10, 20}, Flow.columns(new int[] {10, 20}, 100, 4));
        int[] tight = Flow.columns(new int[] {10, 90}, 54, 4);
        assertEquals(10, tight[0], "a short column keeps its width");
        assertEquals(40, tight[1]);
    }

    private static void at(Projection p, double x, double y, double z, double right, double down) {
        assertEquals(right, p.x(x, y, z), 1e-6);
        assertEquals(down, p.y(x, y, z), 1e-6);
    }

    @Test void theViewTurnsRoundTheMiddle() {
        // From the north, looking south: east is on the left.
        at(new Projection(0, 0, 10, 0, 0, 0), 1, 1, 0, -10, -10);
        // From the east, looking west: south is on the left.
        at(new Projection(90, 0, 10, 0, 0, 0), 0, 0, 1, -10, 0);
        // From above: south is up the screen.
        at(new Projection(0, 90, 10, 0, 0, 0), 0, 0, 1, 0, -10);
        assertTrue(new Projection(0, 0, 1, 0, 0, 0).depth(0, 0, -1) > 0, "north is nearer");
    }

    @Test void aFittedSceneStaysInTheBoxAsItTurns() {
        double scale = Projection.fit(1, 200, 120, 11, 2, 3);
        for (int yaw = 0; yaw < 360; yaw += 15) {
            Projection p = new Projection(yaw, 30, scale, 5.5, 1, 1.5);
            for (int corner = 0; corner < 8; corner++) {
                double x = (corner & 1) * 11, y = (corner >> 1 & 1) * 2, z = (corner >> 2) * 3;
                assertTrue(Math.abs(p.x(x, y, z)) <= 100 && Math.abs(p.y(x, y, z)) <= 60, "yaw " + yaw);
            }
        }
    }

    @Test void playbackRunsThroughAndStops() {
        Playback play = new Playback(List.of(2, 3));
        assertTrue(play.playing());
        play.tick();
        assertEquals(0, play.step());
        play.tick();
        assertEquals(1, play.step());
        assertEquals(0, play.time());
        for (int i = 0; i < 10; i++) play.tick();
        assertEquals(1, play.step());
        assertEquals(3, play.time());
        assertFalse(play.playing());
        // Playing again from the end starts over.
        play.toggle();
        assertTrue(play.playing());
        assertEquals(0, play.step());
    }

    @Test void stepsBackAndForth() {
        Playback play = new Playback(List.of(20, 20, 20));
        play.forward();
        assertEquals(1, play.step());
        assertFalse(play.playing());
        play.forward();
        play.forward();
        assertEquals(2, play.step());
        play.back();
        assertEquals(1, play.step());
        assertEquals(20, play.time(), "a step chosen by hand is shown finished");
        play.back();
        play.back();
        assertEquals(0, play.step());
    }

    @Test void playsFromAChosenStep() {
        Playback play = new Playback(List.of(20, 20, 20));
        play.from(2);
        assertTrue(play.playing());
        assertEquals(2, play.step());
        assertEquals(0, play.time());
        play.from(9);
        assertEquals(2, play.step());
        play.from(-1);
        assertEquals(0, play.step());
    }
}
