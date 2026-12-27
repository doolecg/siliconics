package dev.siliconics.block;

import dev.siliconics.core.Side;
import dev.siliconics.core.cable.Slant;
import dev.siliconics.core.cable.Turn;
import java.util.EnumMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** One box of a block drawn from data, in sixteenths of a block. A side without a face is not drawn. */
public record ModelBox(double x0, double y0, double z0, double x1, double y1, double z1, @Nullable Turn turn, @Nullable Slant slant, Map<Side, Face> faces) {
    public ModelBox(double x0, double y0, double z0, double x1, double y1, double z1, @Nullable Turn turn, Map<Side, Face> faces) { this(x0, y0, z0, x1, y1, z1, turn, null, faces); }
    public record Uv(float u0, float v0, float u1, float v1) {}
    /** @param uv null to take the part of the texture that lies over the face */
    public record Face(String texture, @Nullable Uv uv, int rotation, boolean glow) {
        public Face(String texture) { this(texture, null, 0, false); }
    }

    public @Nullable Face face(Side s) { return faces.get(s); }

    /**
     * The part of the texture on a side that has a face, in pixels. A box may reach out of its block, as a plug does that goes into a
     * body set back from its edge. Its picture is then moved back inside the texture, or the face would show whatever lies next to it.
     */
    public Uv uv(Side s) {
        Uv own = faces.get(s).uv();
        return own != null ? own : switch (s) {
            case NORTH -> inside(16 - x1, 16 - y1, 16 - x0, 16 - y0);
            case SOUTH -> inside(x0, 16 - y1, x1, 16 - y0);
            case WEST -> inside(z0, 16 - y1, z1, 16 - y0);
            case EAST -> inside(16 - z1, 16 - y1, 16 - z0, 16 - y0);
            case UP -> inside(x0, z0, x1, z1);
            case DOWN -> inside(x0, 16 - z1, x1, 16 - z0);
        };
    }
    private static Uv inside(double u0, double v0, double u1, double v1) {
        double u = back(u0, u1), v = back(v0, v1);
        return new Uv((float) Math.max(0, u0 + u), (float) Math.max(0, v0 + v), (float) Math.min(16, u1 + u), (float) Math.min(16, v1 + v));
    }
    private static double back(double low, double high) { return low < 0 ? -low : high > 16 ? 16 - high : 0; }

    public static ModelBox of(double x0, double y0, double z0, double x1, double y1, double z1, String texture) {
        return new ModelBox(x0, y0, z0, x1, y1, z1, null, all(new Face(texture)));
    }

    public static Map<Side, Face> all(Face face) {
        Map<Side, Face> m = new EnumMap<>(Side.class);
        for (Side s : Side.ALL) m.put(s, face);
        return m;
    }

    /** A lamp that lies flat on a panel: one face, just clear of the panel at {@code z} so that the two do not flicker. */
    public static ModelBox lamp(double x0, double y0, double x1, double y1, double z, Side side, String texture, boolean glow) {
        double out = z + 0.02 * side.sign();
        Map<Side, Face> m = new EnumMap<>(Side.class);
        m.put(side, new Face(texture, new Uv(0, 0, 16, 16), 0, glow));
        return new ModelBox(x0, y0, Math.min(z, out), x1, y1, Math.max(z, out), null, m);
    }

    /** Whether it is only a picture on another box, with no body of its own to click on or to outline. */
    public boolean flat() { return faces.size() == 1; }

    /** The same box with one side changed. */
    public ModelBox with(Side side, Face face) {
        Map<Side, Face> m = new EnumMap<>(faces);
        m.put(side, face);
        return new ModelBox(x0, y0, z0, x1, y1, z1, turn, slant, m);
    }
}
