package dev.siliconics.core.clean;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.siliconics.core.clean.Joined.Tile;
import org.junit.jupiter.api.Test;

class JoinedTest {
    @Test void loneCornerKeepsItsBorder() {
        assertEquals(Tile.BASE, Joined.tile(false, false, false));
        assertEquals(Tile.BASE, Joined.tile(false, false, true));
    }
    @Test void rowKeepsBorderAboveAndBelow() {
        assertEquals(Tile.H, Joined.tile(true, false, false));
        assertEquals(Tile.H, Joined.tile(true, false, true));
    }
    @Test void columnKeepsBorderAtTheSides() {
        assertEquals(Tile.V, Joined.tile(false, true, false));
        assertEquals(Tile.V, Joined.tile(false, true, true));
    }
    @Test void missingDiagonalLeavesAnInnerCorner() { assertEquals(Tile.CORNER, Joined.tile(true, true, false)); }
    @Test void filledSquareHasNoBorder() { assertEquals(Tile.NONE, Joined.tile(true, true, true)); }

    @Test void suffixesNameTheTextureFiles() {
        assertEquals("", Tile.BASE.suffix());
        assertEquals("_h", Tile.H.suffix());
        assertEquals("_v", Tile.V.suffix());
        assertEquals("_corner", Tile.CORNER.suffix());
        assertEquals("_none", Tile.NONE.suffix());
    }
}
