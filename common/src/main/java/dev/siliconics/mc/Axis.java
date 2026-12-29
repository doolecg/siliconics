package dev.siliconics.mc;

import org.joml.Quaternionf;

public enum Axis {
    XP(1, 0, 0), YP(0, 1, 0), ZP(0, 0, 1);
    private final float x, y, z;
    Axis(float x, float y, float z) { this.x = x; this.y = y; this.z = z; }
    public Quaternionf rotation(float radians) { return new Quaternionf().rotationAxis(radians, x, y, z); }
    public Quaternionf rotationDegrees(float degrees) { return rotation((float) Math.toRadians(degrees)); }
}
