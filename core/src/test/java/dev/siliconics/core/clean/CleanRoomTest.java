package dev.siliconics.core.clean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.siliconics.core.Cell;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CleanRoomTest {
    private static final Cell CONTROLLER = new Cell(10, 100, -4);

    private static double step(double start, double seconds, boolean powered, boolean openSeal, int unsuited,
            boolean dirty) {
        return Cleanliness.step(start, seconds, new Conditions(powered, openSeal, unsuited, dirty));
    }

    @Test void risesWithPower() {
        assertEquals(30, step(0, 30, true, false, 0, false));
        assertEquals(100, step(95, 30, true, false, 0, false));
    }
    @Test void openDoorLowers() { assertEquals(40, step(90, 10, true, true, 0, false)); }
    @Test void noPowerLowers() { assertEquals(70, step(90, 10, false, false, 0, false)); }
    @Test void noSuitLowers() {
        assertEquals(80, step(90, 10, true, false, 1, false));
        assertEquals(70, step(90, 10, true, false, 2, false));
    }
    @Test void dirtyMachinesStopTheRise() { assertEquals(50, step(50, 10, true, false, 0, true)); }
    @Test void neverBelowZero() { assertEquals(0, step(3, 10, false, true, 3, false)); }
    @Test void needsNinety() {
        assertTrue(Cleanliness.clean(90));
        assertFalse(Cleanliness.clean(89.999));
    }

    /** A sealed room with its controller at {@link #CONTROLLER}; {@code floor} is the floor's lowest corner. */
    private static Map<Cell, BlockRole> room(int width, int height, int depth) {
        Map<Cell, BlockRole> blocks = new HashMap<>();
        for (int x = 0; x < width; x++) for (int y = 0; y < height; y++) for (int z = 0; z < depth; z++) {
            boolean side = x == 0 || z == 0 || x == width - 1 || z == depth - 1;
            boolean top = y == height - 1;
            BlockRole role = top && !side ? BlockRole.FILTER : side || top || y == 0 ? BlockRole.WALL : BlockRole.AIR;
            blocks.put(at(width, height, depth, x, y, z), role);
        }
        blocks.put(CONTROLLER, BlockRole.CONTROLLER);
        return blocks;
    }

    private static Cell at(int width, int height, int depth, int x, int y, int z) {
        return new Cell(CONTROLLER.x() - width / 2 + x, CONTROLLER.y() - height + 1 + y,
                CONTROLLER.z() - depth / 2 + z);
    }

    private static RoomCheck check(Map<Cell, BlockRole> blocks) {
        return RoomCheck.of(c -> blocks.getOrDefault(c, BlockRole.AIR), CONTROLLER);
    }

    @Test void everySizeForms() {
        for (int w = 5; w <= 15; w += 2) for (int h = 5; h <= 15; h += 2) for (int d = 5; d <= 15; d += 2) {
            assertEquals(new RoomCheck.Formed(w, h, d), check(room(w, h, d)));
        }
    }
    @Test void glassDoorsAndAllowedMachinesForm() {
        Map<Cell, BlockRole> blocks = room(7, 5, 9);
        blocks.put(at(7, 5, 9, 0, 2, 4), BlockRole.GLASS);
        blocks.put(at(7, 5, 9, 3, 1, 0), BlockRole.DOOR);
        blocks.put(at(7, 5, 9, 3, 1, 4), BlockRole.ALLOWED);
        assertEquals(new RoomCheck.Formed(7, 5, 9), check(blocks));
    }
    @Test void findsMissingWall() {
        for (Cell hole : new Cell[] {at(9, 7, 9, 0, 3, 4), at(9, 7, 9, 0, 0, 0), at(9, 7, 9, 4, 0, 4)}) {
            Map<Cell, BlockRole> blocks = room(9, 7, 9);
            blocks.remove(hole);
            assertEquals(new RoomCheck.Fault(hole, Reason.MISSING_SHELL), check(blocks));
        }
    }
    @Test void namesOpenDoor() {
        Map<Cell, BlockRole> blocks = room(7, 7, 7);
        Cell door = at(7, 7, 7, 6, 1, 3);
        blocks.put(door, BlockRole.OPEN_DOOR);
        assertEquals(new RoomCheck.Fault(door, Reason.OPEN_DOOR), check(blocks));
        assertTrue(Reason.OPEN_DOOR.breaksSeal());
    }
    @Test void ceilingNeedsFilters() {
        Map<Cell, BlockRole> blocks = room(7, 7, 7);
        Cell cell = at(7, 7, 7, 2, 6, 2);
        blocks.put(cell, BlockRole.WALL);
        assertEquals(new RoomCheck.Fault(cell, Reason.MISSING_FILTER), check(blocks));
    }
    @Test void namesDirtyBlock() {
        Map<Cell, BlockRole> blocks = room(7, 7, 7);
        Cell furnace = at(7, 7, 7, 3, 1, 3);
        blocks.put(furnace, BlockRole.DIRTY);
        assertEquals(new RoomCheck.Fault(furnace, Reason.DIRTY_BLOCK), check(blocks));
        assertFalse(Reason.DIRTY_BLOCK.breaksSeal());
        assertEquals("siliconics.cleanroom.fault.dirty_block", Reason.DIRTY_BLOCK.key());
    }
    @Test void refusesOtherBlocksInside() {
        Map<Cell, BlockRole> blocks = room(5, 5, 5);
        Cell dirt = at(5, 5, 5, 1, 1, 1);
        blocks.put(dirt, BlockRole.OTHER);
        assertEquals(new RoomCheck.Fault(dirt, Reason.NOT_ALLOWED), check(blocks));
    }
    @Test void roomsOutsideTheSizeLimitsDoNotForm() {
        assertTrue(check(room(17, 7, 7)) instanceof RoomCheck.Fault);
        assertTrue(check(room(3, 5, 5)) instanceof RoomCheck.Fault);
    }
    @Test void needsItsController() {
        Map<Cell, BlockRole> blocks = room(5, 5, 5);
        blocks.put(CONTROLLER, BlockRole.FILTER);
        assertEquals(new RoomCheck.Fault(CONTROLLER, Reason.NO_CONTROLLER), check(blocks));
    }
}
