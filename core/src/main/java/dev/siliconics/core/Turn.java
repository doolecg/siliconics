package dev.siliconics.core;

import java.util.ArrayList;
import java.util.List;

/** One of the 24 ways a block can be turned round, followed by a move. */
public record Turn(Side east, Side up, Side south, Cell by) {
    /** Every way of turning without a move: left alone first, then those about the upright axis. */
    public static final List<Turn> ALL = all();

    private static List<Turn> all() {
        List<Turn> out = new ArrayList<>(List.of(new Turn(Side.EAST, Side.UP, Side.SOUTH, new Cell(0, 0, 0))));
        for (Side up : List.of(Side.UP, Side.DOWN, Side.NORTH, Side.SOUTH, Side.WEST, Side.EAST)) for (Side east : Side.ALL) {
            if (east.axis() == up.axis()) continue;
            // South is east crossed with up, so that nothing is mirrored.
            Cell south = new Cell(east.dy * up.dz - east.dz * up.dy, east.dz * up.dx - east.dx * up.dz, east.dx * up.dy - east.dy * up.dx);
            Turn t = new Turn(east, up, new Cell(0, 0, 0).toward(south), new Cell(0, 0, 0));
            if (!out.contains(t)) out.add(t);
        }
        return List.copyOf(out);
    }

    public boolean straight() { return east == Side.EAST && up == Side.UP; }

    public Side apply(Side s) {
        return switch (s) {
            case EAST -> east;
            case WEST -> east.opposite();
            case UP -> up;
            case DOWN -> up.opposite();
            case SOUTH -> south;
            case NORTH -> south.opposite();
        };
    }

    public Cell apply(Cell c) {
        return new Cell(c.x() * east.dx + c.y() * up.dx + c.z() * south.dx + by.x(), c.x() * east.dy + c.y() * up.dy + c.z() * south.dy + by.y(),
                c.x() * east.dz + c.y() * up.dz + c.z() * south.dz + by.z());
    }

    /** The same turn with the move that takes {@code from} to {@code to}. */
    public Turn taking(Cell from, Cell to) {
        Cell at = new Turn(east, up, south, new Cell(0, 0, 0)).apply(from);
        return new Turn(east, up, south, new Cell(to.x() - at.x(), to.y() - at.y(), to.z() - at.z()));
    }
}
