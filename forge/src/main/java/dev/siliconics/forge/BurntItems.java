package dev.siliconics.forge;

import dev.siliconics.mc.BaseItem;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IWorldEventListener;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.jspecify.annotations.Nullable;

/** Tells an item of the mod that it burnt or was blown up while it lay in the world. The game says so to nobody before newer versions. */
final class BurntItems implements IWorldEventListener {
    @Override public void onEntityRemoved(Entity entity) {
        // One that was picked up, or went with its chunk, still has its health.
        if (!(entity instanceof EntityItem lying) || !(lying.getItem().getItem() instanceof BaseItem item)) return;
        if (ReflectionHelper.<Integer, EntityItem>getPrivateValue(EntityItem.class, lying, "health", "field_70291_e") <= 0) item.onDestroyed(lying);
    }

    @Override public void notifyBlockUpdate(World level, BlockPos pos, IBlockState was, IBlockState now, int flags) {}
    @Override public void notifyLightSet(BlockPos pos) {}
    @Override public void markBlockRangeForRenderUpdate(int x, int y, int z, int toX, int toY, int toZ) {}
    @Override public void playSoundToAllNearExcept(@Nullable EntityPlayer not, SoundEvent sound, SoundCategory category, double x, double y, double z, float volume, float pitch) {}
    @Override public void playRecord(SoundEvent sound, BlockPos pos) {}
    @Override public void spawnParticle(int id, boolean always, double x, double y, double z, double dx, double dy, double dz, int... with) {}
    @Override public void spawnParticle(int id, boolean always, boolean fewer, double x, double y, double z, double dx, double dy, double dz, int... with) {}
    @Override public void onEntityAdded(Entity entity) {}
    @Override public void broadcastSound(int sound, BlockPos pos, int data) {}
    @Override public void playEvent(EntityPlayer player, int type, BlockPos pos, int data) {}
    @Override public void sendBlockBreakProgress(int breaker, BlockPos pos, int progress) {}
}
