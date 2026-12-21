package dev.siliconics.core.cable;

/** Axis-aligned bounds in sixteenths of a block. */
public record Aabb(double x0, double y0, double z0, double x1, double y1, double z1) {
    static final double TOLERANCE = 1e-3;

    public boolean overlaps(Aabb other) {
        return x0 < other.x1 - TOLERANCE && other.x0 < x1 - TOLERANCE
                && y0 < other.y1 - TOLERANCE && other.y0 < y1 - TOLERANCE
                && z0 < other.z1 - TOLERANCE && other.z0 < z1 - TOLERANCE;
    }

    Aabb shift(double x, double y, double z) {
        return new Aabb(x0 + x, y0 + y, z0 + z, x1 + x, y1 + y, z1 + z);
    }
}
