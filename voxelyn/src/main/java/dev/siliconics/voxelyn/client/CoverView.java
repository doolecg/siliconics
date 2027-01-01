package dev.siliconics.voxelyn.client;

import dev.siliconics.cable.CableEntity;
import dev.siliconics.voxelyn.VoxelynPlatform;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;

/** The world as the block under a cover sees it: itself, with its own data, where the cable is. */
record CoverView(BlockAndTintGetter level, BlockPos pos, BlockEntity entity) implements BlockAndTintGetter {
    static BlockAndTintGetter at(BlockAndTintGetter level, BlockPos pos, BlockState cover) {
        if (level.getBlockEntity(pos) instanceof CableEntity cable && cable.coverModel() instanceof VoxelynPlatform.Cover c
                && c.entity().getBlockState() == cover) return new CoverView(level, pos, c.entity());
        return level;
    }

    @Override public @Nullable BlockEntity getBlockEntity(BlockPos at) { return pos.equals(at) ? entity : level.getBlockEntity(at); }
    @Override public BlockState getBlockState(BlockPos at) { return pos.equals(at) ? entity.getBlockState() : level.getBlockState(at); }
    @Override public FluidState getFluidState(BlockPos at) { return pos.equals(at) ? getBlockState(at).getFluidState() : level.getFluidState(at); }
    @Override public CardinalLighting cardinalLighting() { return level.cardinalLighting(); }
    @Override public LevelLightEngine getLightEngine() { return level.getLightEngine(); }
    @Override public int getBlockTint(BlockPos at, ColorResolver resolver) { return level.getBlockTint(at, resolver); }
    @Override public int getHeight() { return level.getHeight(); }
    @Override public int getMinY() { return level.getMinY(); }
}
