package dev.siliconics.mc;

import net.minecraft.entity.Entity;
import org.jspecify.annotations.Nullable;

public record EntityCollisionContext(@Nullable Entity entity) implements CollisionContext {
    public @Nullable Entity getEntity() { return entity; }
}
