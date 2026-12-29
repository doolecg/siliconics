package dev.siliconics.mc;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.passive.EntityWaterMob;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import org.jspecify.annotations.Nullable;

/** A kind of creature by its id. */
public record EntityType<T extends Entity>(ResourceLocation id) {
    public Component getDescription() { return Component.translatable("entity." + EntityList.getTranslationName(id) + ".name"); }
    private @Nullable Class<? extends Entity> type() { EntityEntry e = ForgeRegistries.ENTITIES.getValue(id); return e == null ? null : e.getEntityClass(); }
    public boolean is(Class<?> kind) { return type() != null && kind.isAssignableFrom(type()); }
    public boolean canSummon() { return type() != null; }
    public Holder<EntityType<?>> builtInRegistryHolder() { return BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(this); }
    public @Nullable Entity create(World level) { return EntityList.createEntityByIDFromName(id, level); }
    public MobCategory getCategory() { return is(EntityWaterMob.class) ? MobCategory.WATER_CREATURE : is(IMob.class) ? MobCategory.MONSTER : MobCategory.CREATURE; }
    /** The room one of these needs when it stands with its feet there. */
    public AxisAlignedBB getSpawnAABB(World level, double x, double y, double z) {
        Entity e = create(level);
        float half = e == null ? 0.5f : e.width / 2, tall = e == null ? 1 : e.height;
        return new AxisAlignedBB(x - half, y, z - half, x + half, y + tall, z + half);
    }
    public @Nullable Entity spawn(WorldServer level, BlockPos at) {
        Entity e = create(level);
        if (e == null) return null;
        e.setLocationAndAngles(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, level.rand.nextFloat() * 360, 0);
        if (e instanceof EntityLiving mob && !net.minecraftforge.event.ForgeEventFactory.doSpecialSpawn(mob, level, at.getX() + 0.5f, at.getY(), at.getZ() + 0.5f, null)) mob.onInitialSpawn(level.getDifficultyForLocation(at), null);
        return level.spawnEntity(e) ? e : null;
    }
}
