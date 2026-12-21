package dev.siliconics.core;

/** The six faces of a block, in the same order as Minecraft's Direction so ordinals convert directly. */
public enum Side {
    DOWN(0, -1, 0), UP(0, 1, 0), NORTH(0, 0, -1), SOUTH(0, 0, 1), WEST(-1, 0, 0), EAST(1, 0, 0);

    public static final Side[] ALL = values();
    public final int dx, dy, dz;

    Side(int dx, int dy, int dz) { this.dx = dx; this.dy = dy; this.dz = dz; }

    /** 0 for x, 1 for y, 2 for z. */
    public int axis() { return dx != 0 ? 0 : dy != 0 ? 1 : 2; }
    /** +1 or -1 along {@link #axis()}. */
    public int sign() { return dx + dy + dz; }
    public Side opposite() { return ALL[ordinal() ^ 1]; }
}
