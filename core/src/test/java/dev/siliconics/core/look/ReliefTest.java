package dev.siliconics.core.look;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ReliefTest {
    private static List<Relief.Piece> opening() { return Relief.cut(0, 0, 16, 16, (u, v) -> u >= 4 && u < 12 && v >= 4 && v < 12 ? 2 : 0); }

    @Test void coversEveryPixelOnce() {
        double area = opening().stream().filter(p -> p.edge() == Relief.Edge.FRONT).mapToDouble(p -> (p.u1() - p.u0()) * (p.v1() - p.v0())).sum();
        assertEquals(256, area);
    }

    @Test void anOpeningHasFourWallsThatLookInwards() {
        List<Relief.Piece> walls = opening().stream().filter(p -> p.edge() != Relief.Edge.FRONT).toList();
        assertEquals(4, walls.size());
        assertTrue(walls.stream().allMatch(p -> p.near() == 0 && p.far() == 2));
        // The wall on the left of the opening looks to the right, and shows the frame it belongs to.
        Relief.Piece left = walls.stream().filter(p -> p.edge() == Relief.Edge.RIGHT).findFirst().orElseThrow();
        assertEquals(4, left.u0());
        assertEquals(3, left.picture()[0]);
    }

    @Test void aFlatSideIsOnePiece() { assertEquals(1, Relief.cut(0, 0, 16, 16, (u, v) -> 0).size()); }

    @Test void aLampIsAPieceOfItsOwn() {
        List<Relief.Piece> lamp = Relief.cut(0, 0, 16, 16, (u, v) -> 0, (u, v) -> u >= 7 && u < 9 && v >= 7 && v < 9).stream().filter(Relief.Piece::lit).toList();
        assertEquals(1, lamp.size());
        assertArrayEquals(new double[] {7, 7, 9, 9}, lamp.getFirst().picture());
    }

    @Test void aLitEdgeLightsItsWall() {
        assertTrue(Relief.cut(0, 0, 16, 16, (u, v) -> u < 4 ? 0 : 2, (u, v) -> u == 3).stream().filter(p -> p.edge() != Relief.Edge.FRONT).allMatch(Relief.Piece::lit));
    }
}
