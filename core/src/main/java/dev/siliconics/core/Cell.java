package dev.siliconics.core;

/** A block position. */
public record Cell(int x, int y, int z) {
    public Cell step(Side s) { return new Cell(x + s.dx, y + s.dy, z + s.dz); }

    /** The side of this cell that touches {@code other}, or null if they are not neighbours. */
    public Side toward(Cell other) {
        for (Side s : Side.ALL) if (other.x == x + s.dx && other.y == y + s.dy && other.z == z + s.dz) return s;
        return null;
    }
}
