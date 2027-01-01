package dev.siliconics.core.bank;

import dev.siliconics.core.Maths;
import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where the windows of a power bank are. Columns of outer faces that stand side by side with the same foot and top form one
 * panel, and each panel has one window in its middle. All places are in pixels, sixteen to a block, from the lower left corner
 * as somebody outside sees it.
 */
public final class Windows {
    private Windows() {}

    /** The sides that have windows. */
    public static final List<Side> SIDES = List.of(Side.NORTH, Side.SOUTH, Side.WEST, Side.EAST);
    /** Pixels between a pane and the foot and the top of its panel. */
    public static final int EDGE = 4;

    /** An area that includes {@code left} and {@code bottom} but not {@code right} and {@code top}. */
    public record Pane(int left, int bottom, int right, int top) {
        public boolean has(int x, int y) { return x >= left && x < right && y >= bottom && y < top; }
        /** The same area seen from a place that lies this far to the right and up. */
        public Pane from(int x, int y) { return new Pane(left - x, bottom - y, right - x, top - y); }
        /** Whether the block at 0, 0 shows part of it or of the frame around it, which is {@code frame} wide. */
        public boolean meets(int frame) { return right + frame > 0 && left - frame < 16 && top + frame > 0 && bottom - frame < 16; }
    }

    /** The only place that says how large a window is: the pane of a panel that is so many blocks wide and high. */
    public static Pane pane(int wide, int high) {
        // About a third of the width: 6, 12, 16, 22 and 26 pixels for one to five blocks. Measured from the middle, so that both halves are whole pixels.
        int middle = 8 * wide, half = (5 * wide + 2) / 2;
        return new Pane(middle - half, EDGE, middle + half, 16 * high - EDGE);
    }

    /** Which way is right for somebody who looks at this side from outside. */
    static Side right(Side side) {
        return switch (side) { case NORTH -> Side.WEST; case SOUTH -> Side.EAST; case WEST -> Side.SOUTH; case EAST -> Side.NORTH; default -> throw new IllegalArgumentException("no window on " + side); };
    }

    /**
     * @param panes for each block with a window on one of its sides, that whole window as seen from the block, so it may reach far beyond it
     * @param foot height of the lowest row of any pane, and {@code top} the height just over the highest one, both in pixels of the world
     */
    public record Plan(Map<Cell, Map<Side, Pane>> panes, int foot, int top) {
        /** Rows that the level can rise by. */
        public int rows() { return top - foot; }
    }

    /** @param frame how far the frame reaches around a pane. A block that only has part of the frame gets the window as well */
    public static Plan of(Collection<Cell> blocks, int frame) {
        Set<Cell> all = blocks instanceof Set<Cell> s ? s : new HashSet<>(blocks);
        Map<Cell, Map<Side, Pane>> out = new HashMap<>();
        int foot = Integer.MAX_VALUE, top = Integer.MIN_VALUE;
        for (Side side : SIDES) {
            Side right = right(side), left = right.opposite();
            for (Cell c : all) {
                if (!outer(all, c, side) || outer(all, c.step(Side.DOWN), side)) continue;
                int high = height(all, c, side);
                if (panel(all, c.step(left), side, high)) continue;
                int wide = 1;
                for (Cell next = c.step(right); panel(all, next, side, high); next = next.step(right)) wide++;
                Pane pane = pane(wide, high);
                foot = Math.min(foot, 16 * c.y() + pane.bottom());
                top = Math.max(top, 16 * c.y() + pane.top());
                Cell column = c;
                for (int x = 0; x < wide; x++, column = column.step(right)) {
                    Cell at = column;
                    for (int y = 0; y < high; y++, at = at.step(Side.UP)) {
                        Pane here = pane.from(16 * x, 16 * y);
                        if (here.meets(frame)) out.computeIfAbsent(at, k -> new EnumMap<>(Side.class)).put(side, here);
                    }
                }
            }
        }
        return new Plan(out, foot, top);
    }

    private static boolean outer(Set<Cell> all, Cell c, Side side) { return all.contains(c) && !all.contains(c.step(side)); }
    private static int height(Set<Cell> all, Cell foot, Side side) {
        int n = 1;
        for (Cell at = foot.step(Side.UP); outer(all, at, side); at = at.step(Side.UP)) n++;
        return n;
    }
    /** Whether a column starts here and is as high as its neighbour. */
    private static boolean panel(Set<Cell> all, Cell foot, Side side, int high) {
        return outer(all, foot, side) && !outer(all, foot.step(Side.DOWN), side) && height(all, foot, side) == high;
    }

    /** Rows of the bright surface of the level. The lowest of them may lie in the block under the one that has the highest. */
    public static final int SURFACE = 2;
    /** What {@link #lit} gives for a block that lies wholly under that surface. */
    public static final int UNDER = 16 + SURFACE;

    /** Lit rows over the lowest one for a store that is so full. A drop shows, and only a full store looks full. */
    public static int level(long stored, long capacity, int rows) {
        if (stored <= 0 || capacity <= 0) return 0;
        if (stored >= capacity) return rows;
        return Maths.clamp(Math.round((double) stored / capacity * rows), 1, rows - 1);
    }

    /** How many rows the level reaches over the foot of the blocks at this height, from 0 to {@link #UNDER}. */
    public static int lit(Plan plan, int level, int y) {
        if (level <= 0) return 0;
        return Maths.clamp(plan.foot() + level - 16L * y, 0, UNDER);
    }
}
