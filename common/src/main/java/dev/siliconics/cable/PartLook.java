package dev.siliconics.cable;

import dev.siliconics.block.ModelBox;
import dev.siliconics.block.ModelBox.Face;
import dev.siliconics.core.Side;
import java.util.EnumMap;
import java.util.Map;

/** Turns the look of a part, which is drawn for the north side, to the side it is on. */
public final class PartLook {
    private PartLook() {}

    /** Where each side of the north part ends up. The part is turned around y for walls, and tipped for floor and ceiling. */
    public static Side turn(Side s, Side to) {
        return switch (to) {
            case NORTH -> s;
            case SOUTH -> switch (s) { case NORTH -> Side.SOUTH; case SOUTH -> Side.NORTH; case EAST -> Side.WEST; case WEST -> Side.EAST; default -> s; };
            case EAST -> switch (s) { case NORTH -> Side.EAST; case EAST -> Side.SOUTH; case SOUTH -> Side.WEST; case WEST -> Side.NORTH; default -> s; };
            case WEST -> switch (s) { case NORTH -> Side.WEST; case WEST -> Side.SOUTH; case SOUTH -> Side.EAST; case EAST -> Side.NORTH; default -> s; };
            case UP -> switch (s) { case NORTH -> Side.UP; case UP -> Side.SOUTH; case SOUTH -> Side.DOWN; case DOWN -> Side.NORTH; default -> s; };
            case DOWN -> switch (s) { case NORTH -> Side.DOWN; case DOWN -> Side.SOUTH; case SOUTH -> Side.UP; case UP -> Side.NORTH; default -> s; };
        };
    }

    /** Where a point of the north part ends up. */
    public static double[] point(double x, double y, double z, Side to) {
        return switch (to) {
            case NORTH -> new double[] {x, y, z};
            case SOUTH -> new double[] {16 - x, y, 16 - z};
            case EAST -> new double[] {16 - z, y, x};
            case WEST -> new double[] {z, y, 16 - x};
            case UP -> new double[] {x, 16 - z, y};
            case DOWN -> new double[] {x, z, 16 - y};
        };
    }

    public static ModelBox turn(ModelBox b, Side to) {
        if (to == Side.NORTH) return b;
        double[] p = point(b.x0(), b.y0(), b.z0(), to), q = point(b.x1(), b.y1(), b.z1(), to);
        Map<Side, Face> faces = new EnumMap<>(Side.class);
        b.faces().forEach((s, f) -> {
            // The top and bottom of a part on a wall keep their picture upright by turning it with the part.
            int spin = s == Side.UP ? switch (to) { case EAST -> 90; case SOUTH -> 180; case WEST -> 270; default -> 0; }
                    : s == Side.DOWN ? switch (to) { case EAST -> 270; case SOUTH -> 180; case WEST -> 90; default -> 0; } : 0;
            // A picture without its own cut-out is taken from where the face lies, so fix it to where it lay on the north side.
            ModelBox.Uv uv = f.uv() != null ? f.uv() : lying(b, s);
            faces.put(turn(s, to), new Face(f.texture(), uv, (f.rotation() + spin) % 360, f.glow()));
        });
        return new ModelBox(Math.min(p[0], q[0]), Math.min(p[1], q[1]), Math.min(p[2], q[2]), Math.max(p[0], q[0]), Math.max(p[1], q[1]), Math.max(p[2], q[2]), null, faces);
    }

    private static ModelBox.Uv lying(ModelBox b, Side s) {
        return switch (s) {
            case NORTH -> uv(16 - b.x1(), 16 - b.y1(), 16 - b.x0(), 16 - b.y0());
            case SOUTH -> uv(b.x0(), 16 - b.y1(), b.x1(), 16 - b.y0());
            case WEST -> uv(b.z0(), 16 - b.y1(), b.z1(), 16 - b.y0());
            case EAST -> uv(16 - b.z1(), 16 - b.y1(), 16 - b.z0(), 16 - b.y0());
            case UP -> uv(b.x0(), b.z0(), b.x1(), b.z1());
            case DOWN -> uv(b.x0(), 16 - b.z1(), b.x1(), 16 - b.z0());
        };
    }
    private static ModelBox.Uv uv(double a, double b, double c, double d) { return new ModelBox.Uv((float) a, (float) b, (float) c, (float) d); }
}
