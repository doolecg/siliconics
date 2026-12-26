package dev.siliconics.core.guide;

/**
 * A view of a scene from outside, without perspective. At {@code yaw} 0 the viewer stands to the north and looks south, and a larger
 * yaw carries them round towards the east; {@code pitch} raises them. Positions on screen are from the middle of the view, with y
 * down, and {@code cx, cy, cz} is the point of the scene that lands there.
 */
public record Projection(float yaw, float pitch, double scale, double cx, double cy, double cz) {
    private double sin() { return Math.sin(Math.toRadians(yaw)); }
    private double cos() { return Math.cos(Math.toRadians(yaw)); }
    private double up() { return Math.sin(Math.toRadians(pitch)); }
    private double level() { return Math.cos(Math.toRadians(pitch)); }

    public double x(double px, double py, double pz) { return (-cos() * (px - cx) - sin() * (pz - cz)) * scale; }

    public double y(double px, double py, double pz) {
        return -(-sin() * up() * (px - cx) + level() * (py - cy) + cos() * up() * (pz - cz)) * scale;
    }

    /** Larger is nearer to the viewer. */
    public double depth(double px, double py, double pz) {
        return (sin() * level() * (px - cx) + up() * (py - cy) - cos() * level() * (pz - cz)) * scale;
    }

    /** Pixels per block at which a scene of this size stays inside the view however it is turned. */
    public static double fit(float zoom, int width, int height, int sizeX, int sizeY, int sizeZ) {
        double across = Math.hypot(sizeX, sizeZ);
        return zoom * 0.95 * Math.min(width / across, height / (sizeY + across * 0.6));
    }
}
