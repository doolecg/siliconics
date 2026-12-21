package dev.siliconics.block;

import dev.siliconics.core.Side;
import dev.siliconics.core.look.Relief;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Sides with depth for blocks drawn from data, like those that tools/relief.py gives the fixed models. */
public final class ReliefBox {
    private ReliefBox() {}

    /** The pressed louvres of a machine's side: dark slots between lips that stand out. */
    public static final Relief.Depth LOUVRES = (u, v) -> in(u, v, 4, 5, 8, 6) ? v % 2 == 1 ? 1.75 : 0 : panel(u, v);
    /** The hatch on top of a machine, in its groove. */
    public static final Relief.Depth HATCH = (u, v) -> in(u, v, 5, 5, 6, 6) ? 0 : in(u, v, 4, 4, 8, 8) ? 1.5 : panel(u, v);

    public static boolean in(int u, int v, int x, int y, int w, int h) { return u >= x && u < x + w && v >= y && v < y + h; }
    /** The sunk middle of the plain casing. */
    public static double panel(int u, int v) { return in(u, v, 2, 2, 12, 12) ? 0.5 : 0; }

    /** For each side: the way its picture runs, as the sides that it runs towards from left to right and from top to bottom. */
    private static Side right(Side s) { return switch (s) { case NORTH -> Side.WEST; case WEST -> Side.SOUTH; case EAST -> Side.NORTH; default -> Side.EAST; }; }
    private static Side down(Side s) { return switch (s) { case UP -> Side.SOUTH; case DOWN -> Side.NORTH; default -> Side.DOWN; }; }

    /** @param texture the picture of each piece, which is the same one for most blocks */
    public static void add(List<ModelBox> out, Side side, Relief.Depth depth, Function<Relief.Piece, String> texture) {
        Side right = right(side), down = down(side);
        for (Relief.Piece p : Relief.cut(0, 0, 16, 16, depth)) {
            double[] from = new double[3], to = new double[3];
            span(from, to, right, p.u0(), p.u1());
            span(from, to, down, p.v0(), p.v1());
            span(from, to, side.opposite(), p.near(), p.far());
            Side looks = switch (p.edge()) { case FRONT -> side; case LEFT -> right.opposite(); case RIGHT -> right; case UP -> down.opposite(); case DOWN -> down; };
            // The strip of picture on a wall runs along the wall. On some sides that is across the way the game lays pictures.
            boolean upright = p.edge() == Relief.Edge.LEFT || p.edge() == Relief.Edge.RIGHT;
            boolean straight = p.edge() == Relief.Edge.FRONT || (down(looks).axis() == (upright ? down : right).axis()) == upright;
            double[] uv = p.picture();
            Map<Side, ModelBox.Face> face = new EnumMap<>(Side.class);
            face.put(looks, new ModelBox.Face(texture.apply(p), new ModelBox.Uv((float) uv[0], (float) uv[1], (float) uv[2], (float) uv[3]), straight ? 0 : 90, false));
            out.add(new ModelBox(from[0], from[1], from[2], to[0], to[1], to[2], null, face));
        }
    }

    private static void span(double[] from, double[] to, Side along, double low, double high) {
        from[along.axis()] = along.sign() > 0 ? low : 16 - high;
        to[along.axis()] = along.sign() > 0 ? high : 16 - low;
    }
}
