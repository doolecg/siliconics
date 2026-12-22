package dev.siliconics.core.look;

import java.util.ArrayList;
import java.util.List;

/**
 * Cuts one side of a block into pieces that follow its picture, so that openings are sunk and parts stand out. Places are in
 * pixels of the picture, from its top left corner, and depths in sixteenths of a block behind the front. The blocks with fixed
 * models get the same from tools/relief.py.
 */
public final class Relief {
    private Relief() {}

    /** Which way a piece looks: out of the side like the side itself, or towards one edge of the picture. */
    public enum Edge { FRONT, LEFT, RIGHT, UP, DOWN }

    /** How deep a pixel lies. It is also asked about the pixels just outside the picture, from -1 to 16. */
    public interface Depth { double at(int u, int v); }

    /** Whether a pixel gives light. */
    public interface Lit { boolean at(int u, int v); }

    /**
     * @param near where the piece starts and {@code far} where it ends. Both are the same for one that looks out
     * @param picture the part of the picture it shows: left, top, right, bottom
     * @param lit whether that part gives light
     */
    public record Piece(Edge edge, double u0, double v0, double u1, double v1, double near, double far, double[] picture, boolean lit) {}

    /** The pieces of the pixels from {@code u0, v0} up to but not including {@code u1, v1}. */
    public static List<Piece> cut(int u0, int v0, int u1, int v1, Depth depth) { return cut(u0, v0, u1, v1, depth, (u, v) -> false); }

    /** The same, with no piece both lit and unlit. */
    public static List<Piece> cut(int u0, int v0, int u1, int v1, Depth depth, Lit lit) {
        List<Piece> out = new ArrayList<>();
        boolean[][] done = new boolean[16][16];
        for (int v = v0; v < v1; v++) for (int u = u0; u < u1; u++) {
            if (done[v][u]) continue;
            double d = depth.at(u, v);
            boolean on = lit.at(u, v);
            int right = u + 1, bottom = v + 1;
            while (right < u1 && !done[v][right] && depth.at(right, v) == d && lit.at(right, v) == on) right++;
            while (bottom < v1 && level(done, u, right, bottom, d, depth, on, lit)) bottom++;
            for (int y = v; y < bottom; y++) for (int x = u; x < right; x++) done[y][x] = true;
            out.add(new Piece(Edge.FRONT, u, v, right, bottom, d, d, new double[] {u, v, right, bottom}, on));
        }
        for (int v = v0; v < v1; v++) for (int way : new int[] {-1, 1}) walls(out, depth, lit, v, u0, u1, way, false);
        for (int u = u0; u < u1; u++) for (int way : new int[] {-1, 1}) walls(out, depth, lit, u, v0, v1, way, true);
        return out;
    }

    private static boolean level(boolean[][] done, int from, int to, int v, double d, Depth depth, boolean on, Lit lit) {
        for (int u = from; u < to; u++) if (done[v][u] || depth.at(u, v) != d || lit.at(u, v) != on) return false;
        return true;
    }

    /** The walls along one row or column of pixels, where it stands out from the next one. Equal stretches are one piece. */
    private static void walls(List<Piece> out, Depth depth, Lit lit, int line, int from, int to, int way, boolean upright) {
        for (int i = from; i < to; ) {
            double near = at(depth, line, i, upright), far = at(depth, line + way, i, upright);
            boolean on = at(lit, line, i, upright);
            int end = i + 1;
            while (end < to && at(depth, line, end, upright) == near && at(depth, line + way, end, upright) == far && at(lit, line, end, upright) == on) end++;
            if (far > near) {
                int edge = way > 0 ? line + 1 : line;
                out.add(upright ? new Piece(way > 0 ? Edge.RIGHT : Edge.LEFT, edge, i, edge, end, near, far, new double[] {line, i, line + 1, end}, on)
                        : new Piece(way > 0 ? Edge.DOWN : Edge.UP, i, edge, end, edge, near, far, new double[] {i, line, end, line + 1}, on));
            }
            i = end;
        }
    }
    private static double at(Depth depth, int line, int along, boolean upright) { return upright ? depth.at(line, along) : depth.at(along, line); }
    private static boolean at(Lit lit, int line, int along, boolean upright) { return upright ? lit.at(line, along) : lit.at(along, line); }
}
