package dev.siliconics.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import org.junit.jupiter.api.Test;

class TurnTest {
    @Test void everyWayOnceWithoutMirrors() {
        assertEquals(24, Turn.ALL.size());
        assertEquals(24, new HashSet<>(Turn.ALL).size());
        assertTrue(Turn.ALL.getFirst().straight());
        assertEquals(1, Turn.ALL.stream().filter(Turn::straight).count());
    }

    @Test void sidesTurnWithTheBlocks() {
        Cell from = new Cell(4, -2, 9);
        for (Turn way : Turn.ALL) {
            Turn t = way.taking(from, new Cell(100, 60, -7));
            assertEquals(new Cell(100, 60, -7), t.apply(from));
            for (Side s : Side.ALL) assertEquals(t.apply(from).step(t.apply(s)), t.apply(from.step(s)));
        }
    }
}
