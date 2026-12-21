package dev.siliconics.core.clean;

/** Which drawing a quarter of a joined block's face takes. */
public final class Joined {
    public enum Tile {
        BASE(""), H("_h"), V("_v"), CORNER("_corner"), NONE("_none");

        private final String suffix;

        Tile(String suffix) { this.suffix = suffix; }

        /** Added to the block's texture name to find the file. */
        public String suffix() { return suffix; }

        /** Whether a pixel belongs to the frame, two pixels wide along every edge that does not join. tools/connected.py draws the same. */
        public boolean frame(int u, int v) {
            boolean side = u < 2 || u > 13, vertical = v < 2 || v > 13;
            return switch (this) {
                case BASE -> side || vertical;
                case H -> vertical;
                case V -> side;
                case CORNER -> side && vertical;
                case NONE -> false;
            };
        }
    }

    private Joined() {}

    /** Each flag says whether the face joins the block beside, above or below, and diagonally from this quarter. */
    public static Tile tile(boolean side, boolean vertical, boolean diagonal) {
        if (side && vertical) return diagonal ? Tile.NONE : Tile.CORNER;
        if (side) return Tile.H;
        return vertical ? Tile.V : Tile.BASE;
    }
}
