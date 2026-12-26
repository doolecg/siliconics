package dev.siliconics.core.cable;

import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import java.util.*;

public final class Occupancy {
    private record Solid(Aabb bounds, End part) {}

    private final Map<Cell, List<Solid>> solids = new HashMap<>();
    private final Map<End, List<Aabb>> parts = new HashMap<>();

    public void add(Cell cell, Collection<Box> boxes) {
        change(cell, boxes, true);
    }

    public void remove(Cell cell, Collection<Box> boxes) {
        change(cell, boxes, false);
    }

    private void change(Cell cell, Collection<Box> boxes, boolean add) {
        Set<Aabb> bounds = new LinkedHashSet<>();
        for (Box box : boxes) bounds.add(box.bounds());
        for (Aabb bound : bounds) index(cell, bound, null, add);
    }

    public boolean clear(Cell cell, Collection<Box> boxes) {
        return clear(cell, boxes, List.of());
    }

    boolean clear(Cell cell, Collection<Box> boxes, List<End> ends) {
        Aabb previous = null;
        for (Box box : boxes) {
            Aabb bounds = box.bounds();
            if (bounds.equals(previous)) continue;
            previous = bounds;
            if (withinCell(bounds)) {
                if (hits(bounds, solids.get(cell), ends)) return false;
                continue;
            }
            for (int x = low(bounds.x0()); x <= low(bounds.x1()); x++) {
                for (int y = low(bounds.y0()); y <= low(bounds.y1()); y++) {
                    for (int z = low(bounds.z0()); z <= low(bounds.z1()); z++) {
                        if (hits(bounds.shift(-16.0 * x, -16.0 * y, -16.0 * z),
                                solids.get(offset(cell, x, y, z)), ends)) return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean hits(Aabb bounds, List<Solid> candidates, List<End> ends) {
        if (candidates == null) return false;
        for (Solid solid : candidates) {
            if (bounds.overlaps(solid.bounds()) && (solid.part() == null || !ends.contains(solid.part()))) return true;
        }
        return false;
    }

    /** Adds one component of a face part in cell-local sixteenths of a block. */
    public void addPart(Cell cell, Side side, Aabb bounds) {
        End part = new End(cell, side);
        parts.computeIfAbsent(part, ignored -> new ArrayList<>()).add(bounds);
        index(cell, bounds, part, true);
    }

    public void removePart(Cell cell, Side side, Aabb bounds) {
        End part = new End(cell, side);
        List<Aabb> components = parts.get(part);
        if (components == null || !components.remove(bounds)) return;
        index(cell, bounds, part, false);
        if (components.isEmpty()) parts.remove(part);
    }

    public void removePart(Cell cell, Side side) {
        End part = new End(cell, side);
        List<Aabb> components = parts.remove(part);
        if (components != null) {
            for (Aabb bounds : components) index(cell, bounds, part, false);
        }
    }

    /** Depth of the face part in sixteenths of a block. */
    public double stop(Cell cell, Side side) {
        List<Aabb> components = parts.get(new End(cell, side));
        if (components == null) return 0;
        // The mounting plate sets the plug depth. Details such as lights are only obstacles.
        Aabb mountingPlate = components.getFirst();
        return switch (side) {
            case WEST -> mountingPlate.x1();
            case EAST -> 16 - mountingPlate.x0();
            case DOWN -> mountingPlate.y1();
            case UP -> 16 - mountingPlate.y0();
            case NORTH -> mountingPlate.z1();
            case SOUTH -> 16 - mountingPlate.z0();
        };
    }

    private void index(Cell cell, Aabb bounds, End part, boolean add) {
        for (int x = low(bounds.x0()); x <= low(bounds.x1()); x++) {
            for (int y = low(bounds.y0()); y <= low(bounds.y1()); y++) {
                for (int z = low(bounds.z0()); z <= low(bounds.z1()); z++) {
                    Cell key = offset(cell, x, y, z);
                    Solid solid = new Solid(bounds.shift(-16.0 * x, -16.0 * y, -16.0 * z), part);
                    if (add) {
                        solids.computeIfAbsent(key, ignored -> new ArrayList<>()).add(solid);
                    } else {
                        List<Solid> existing = solids.get(key);
                        if (existing != null && existing.remove(solid) && existing.isEmpty()) solids.remove(key);
                    }
                }
            }
        }
    }

    private static Cell offset(Cell cell, int x, int y, int z) {
        return new Cell(cell.x() + x, cell.y() + y, cell.z() + z);
    }

    private static boolean withinCell(Aabb b) {
        return b.x0() >= 0 && b.y0() >= 0 && b.z0() >= 0 && b.x1() <= 16 && b.y1() <= 16 && b.z1() <= 16;
    }

    private static int low(double value) { return (int) Math.floor(value / 16); }
}
