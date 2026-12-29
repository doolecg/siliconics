package dev.siliconics.mc;

import net.minecraft.entity.Entity;

public interface CollisionContext {
    CollisionContext NONE = new CollisionContext() {};
    static CollisionContext empty() { return NONE; }
    static CollisionContext of(Entity entity) { return new EntityCollisionContext(entity); }
}
