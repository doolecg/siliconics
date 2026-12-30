package dev.siliconics.core.whole;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.siliconics.core.Cell;
import dev.siliconics.core.whole.Plan.Box;
import org.junit.jupiter.api.Test;

class PlanTest {
    private static final String SMALL = """
            # a remark
            3 1 2 core 0 0 0 0 16 16 16
            4 1 0 socket 1 0 0 0 16 8 4
            3 0 2 frame 2 0 0 0 16 16 16
            2 1 2 empty 0 0 0 0 16 16 16
            """;

    @Test void placesAreSeenFromTheCore() {
        Plan p = Plan.read(SMALL);
        assertEquals(4, p.places().size());
        assertEquals(2, p.frames());
        assertEquals(new Cell(0, 0, 0), p.core().at());
        assertEquals(new Cell(1, 0, -2), p.frame(1).at());
        assertEquals(p.frame(2), p.places().getFirst(), "the lowest comes first");
    }

    @Test void turnsToTheRight() {
        // One block to the north lies to the east after a quarter turn to the right.
        assertEquals(new Cell(1, 0, 0), Plan.turned(new Cell(0, 0, -1), 1));
        assertEquals(new Cell(0, 0, 1), Plan.turned(new Cell(0, 0, -1), 2));
        assertEquals(new Cell(-1, 0, 0), Plan.turned(new Cell(0, 0, -1), 3));
        Box north = new Box(2, 0, 0, 5, 8, 4);
        assertEquals(new Box(12, 0, 2, 16, 8, 5), Plan.turned(north, 1));
        Box round = north;
        for (int i = 0; i < 4; i++) round = Plan.turned(round, 1);
        assertEquals(north, round);
        assertEquals(Plan.turned(Plan.turned(north, 1), 1), Plan.turned(north, 2));
        assertEquals(Plan.turned(Plan.turned(north, 2), 1), Plan.turned(north, 3));
    }

    @Test void badPlansAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> Plan.read("0 0 0 frame 1 0 0 0 16 16 16"));
        assertThrows(IllegalArgumentException.class, () -> Plan.read(SMALL + "9 9 9 frame 2 0 0 0 16 16 16"));
        assertThrows(IllegalArgumentException.class, () -> Plan.read(SMALL + "9 9 9 frame 4 0 0 0 16 16 16"));
    }
}
