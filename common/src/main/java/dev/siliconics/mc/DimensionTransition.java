package dev.siliconics.mc;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;

/** Where an entity goes, and what happens to it there. */
public record DimensionTransition(WorldServer level, Vec3d pos, Vec3d speed, float yaw, float pitch, PostDimensionTransition after) {
    @FunctionalInterface public interface PostDimensionTransition { void onTransition(Entity entity); }
    public static final PostDimensionTransition DO_NOTHING = e -> {};
}
