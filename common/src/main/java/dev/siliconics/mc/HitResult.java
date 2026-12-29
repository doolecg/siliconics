package dev.siliconics.mc;

import net.minecraft.util.math.Vec3d;

public abstract class HitResult {
    public enum Type { MISS, BLOCK, ENTITY }
    protected final Vec3d location;
    protected HitResult(Vec3d location) { this.location = location; }
    public Vec3d getLocation() { return location; }
    public abstract Type getType();
}
