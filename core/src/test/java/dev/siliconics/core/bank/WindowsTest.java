package dev.siliconics.core.bank;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import dev.siliconics.core.bank.Windows.Pane;
import dev.siliconics.core.bank.Windows.Plan;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WindowsTest {
    private static Set<Cell> box(int x0, int y0, int z0, int wide, int high, int deep) {
        Set<Cell> out = new HashSet<>();
        for (int x = 0; x < wide; x++) for (int y = 0; y < high; y++) for (int z = 0; z < deep; z++) out.add(new Cell(x0 + x, y0 + y, z0 + z));
        return out;
    }

    /** Lays the pixels of every block side by side: for each side, how often each pixel of the world is glass. */
    private static Map<String, Integer> glass(Set<Cell> blocks, Side side) {
        Map<String, Integer> out = new HashMap<>();
        Plan plan = Windows.of(blocks, 0);
        Side right = Windows.right(side);
        plan.panes().forEach((c, sides) -> {
            Pane p = sides.get(side);
            if (p == null) return;
            assertTrue(blocks.contains(c) && !blocks.contains(c.step(side)), "a window on a face inside the bank");
            int along = right.sign() * (right.axis() == 0 ? c.x() : c.z()), plane = side.axis() == 0 ? c.x() : c.z();
            for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) if (p.has(x, y)) out.merge(plane + ":" + (16 * along + x) + ":" + (16 * c.y() + y), 1, Integer::sum);
        });
        return out;
    }
    private static int faces(Set<Cell> blocks, Side side) { return (int) blocks.stream().filter(c -> !blocks.contains(c.step(side))).count(); }

    /** Every window is there once and whole, and at least half of every wall is steel. */
    private static void whole(Set<Cell> blocks, Side side, int glass) {
        Map<String, Integer> seen = glass(blocks, side);
        assertTrue(seen.values().stream().allMatch(n -> n == 1), "a pixel drawn twice");
        assertEquals(glass, seen.size(), "pixels of glass");
        assertTrue(2 * glass <= 256 * faces(blocks, side), "more glass than steel");
    }
    private static int area(int wide, int high) { return new int[] {0, 6, 12, 16, 22, 26}[wide] * (16 * high - 8); }

    @Test void windowSizeFollowsItsPanel() {
        assertEquals(new Pane(5, 4, 11, 12), Windows.pane(1, 1));
        assertEquals(new Pane(10, 4, 22, 28), Windows.pane(2, 2));
        assertEquals(new Pane(16, 4, 32, 44), Windows.pane(3, 3));
        for (int wide = 1; wide <= 5; wide++) assertEquals(area(wide, 1), (Windows.pane(wide, 1).right() - Windows.pane(wide, 1).left()) * 8);
    }
    @Test void boxHasOneWindowOnEachSide() {
        for (Side s : Windows.SIDES) {
            whole(box(0, 0, 0, 1, 1, 1), s, area(1, 1));
            whole(box(-2, 5, 7, 3, 3, 3), s, area(3, 3));
        }
        whole(box(0, 0, 0, 5, 3, 1), Side.SOUTH, area(5, 3));
        whole(box(0, 0, 0, 5, 3, 1), Side.EAST, area(1, 3));
    }
    @Test void evenWidthHasItsWindowOnTheSeam() {
        whole(box(0, 0, 0, 2, 2, 1), Side.SOUTH, area(2, 2));
        Plan plan = Windows.of(box(0, 0, 0, 2, 1, 1), 0);
        assertEquals(new Pane(10, 4, 22, 12), plan.panes().get(new Cell(0, 0, 0)).get(Side.SOUTH));
        assertEquals(new Pane(-6, 4, 6, 12), plan.panes().get(new Cell(1, 0, 0)).get(Side.SOUTH));
        // From the north the same two blocks are the other way round.
        assertEquals(new Pane(10, 4, 22, 12), plan.panes().get(new Cell(1, 0, 0)).get(Side.NORTH));
    }
    @Test void stepHasOneWindowForEachHeight() {
        Set<Cell> step = box(0, 0, 0, 2, 1, 1);
        step.addAll(box(2, 0, 0, 2, 3, 1));
        for (Side s : new Side[] {Side.NORTH, Side.SOUTH}) whole(step, s, area(2, 1) + area(2, 3));
    }
    @Test void cornerSeenFromAboveHasPanelsOnBothArms() {
        Set<Cell> corner = box(0, 0, 0, 3, 2, 1);
        corner.addAll(box(0, 0, 1, 1, 2, 2));
        whole(corner, Side.SOUTH, area(2, 2) + area(1, 2));
        whole(corner, Side.EAST, area(1, 2) + area(2, 2));
        whole(corner, Side.WEST, area(3, 2));
    }
    @Test void holeSplitsItsColumn() {
        Set<Cell> holed = box(0, 0, 0, 3, 3, 1);
        holed.remove(new Cell(1, 1, 0));
        whole(holed, Side.SOUTH, 2 * area(1, 3) + 2 * area(1, 1));
    }
    @Test void ringHasWindowsInsideToo() {
        Set<Cell> ring = box(0, 0, 0, 3, 1, 3);
        ring.remove(new Cell(1, 0, 1));
        for (Side s : Windows.SIDES) whole(ring, s, area(3, 1) + area(1, 1));
    }
    @Test void addedBlockMovesTheWindowOfTheWall() {
        Pane before = Windows.of(box(0, 0, 0, 2, 1, 1), 0).panes().get(new Cell(0, 0, 0)).get(Side.SOUTH);
        Pane after = Windows.of(box(0, 0, 0, 3, 1, 1), 0).panes().get(new Cell(0, 0, 0)).get(Side.SOUTH);
        assertTrue(!before.equals(after));
    }
    @Test void frameReachesBlocksWithoutGlass() {
        assertTrue(new Pane(16, 4, 30, 12).meets(1));
        assertTrue(!new Pane(16, 4, 30, 12).meets(0));
        assertTrue(!new Pane(17, 4, 30, 12).meets(1));
    }

    private static int lit(Plan p, long percent, int y) { return Windows.lit(p, Windows.level(percent, 100, p.rows()), y); }
    @Test void levelIsOneHeightForAllBlocks() {
        Plan box = Windows.of(box(0, 10, 0, 3, 3, 3), 0);
        assertEquals(40, box.rows());
        for (int y = 10; y < 13; y++) assertEquals(0, lit(box, 0, y));
        // Half of the 40 rows lie over the 4 of the edge, so the surface is 24 pixels up.
        assertEquals(Windows.UNDER, lit(box, 50, 10));
        assertEquals(8, lit(box, 50, 11));
        assertEquals(0, lit(box, 50, 12));
        assertEquals(12, lit(box, 100, 12));

        Set<Cell> step = box(0, 0, 0, 1, 1, 1);
        step.addAll(box(1, 0, 0, 1, 2, 1));
        Plan stepped = Windows.of(step, 0);
        assertEquals(24, stepped.rows());
        assertEquals(16, lit(stepped, 50, 0));
        assertEquals(0, lit(stepped, 50, 1));
        assertEquals(12, lit(stepped, 100, 1));
        // A surface in the lowest row of one block has its second row in the block below.
        assertEquals(17, Windows.lit(stepped, 13, 0));
        assertEquals(1, Windows.lit(stepped, 13, 1));
    }
    @Test void onlyEmptyLooksEmptyAndOnlyFullLooksFull() {
        assertEquals(0, Windows.level(0, 1_000_000, 40));
        assertEquals(1, Windows.level(1, 1_000_000, 40));
        assertEquals(39, Windows.level(999_999, 1_000_000, 40));
        assertEquals(40, Windows.level(1_000_000, 1_000_000, 40));
        // More than it holds, after the setting was lowered.
        assertEquals(40, Windows.level(3_000_000, 1_000_000, 40));
    }
    @Test void blocksBesideTheWindowArePlain() {
        // The pane of a wall of eight is 42 wide and reaches over the four blocks in the middle, on each of four sides.
        assertEquals(4 * 4 * 8, Windows.of(box(0, 0, 0, 8, 8, 8), 1).panes().values().stream().mapToInt(Map::size).sum());
    }
}
