package dev.siliconics.neoforge.client;

import dev.siliconics.cable.CableEntity;
import dev.siliconics.neoforge.compat.FramedCover;
import dev.siliconics.neoforge.compat.CopycatCover;
import dev.siliconics.platform.Platform;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jspecify.annotations.Nullable;

public record CoverView(BlockAndTintGetter level, BlockPos pos, Render render) implements BlockAndTintGetter {
    public record Render(BlockEntity entity, ModelData data) implements Platform.CoverModel {
        public static Render of(BlockEntity entity) {
            String namespace = BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).getNamespace();
            if (namespace.equals("framedblocks") && Platform.GET.modLoaded("framedblocks")) return new Render(entity, FramedCover.modelData(entity));
            if (namespace.equals("copycats") && Platform.GET.modLoaded("copycats")) return new Render(entity, CopycatCover.Client.modelData(entity));
            return new Render(entity, entity.getModelData());
        }
    }

    static BlockAndTintGetter at(BlockAndTintGetter level, BlockPos pos, BlockState cover) {
        if (level.getBlockEntity(pos) instanceof CableEntity cable && cable.coverModel() instanceof Render render
                && render.entity().getBlockState() == cover) return new CoverView(level, pos, render);
        return level;
    }

    @Override public @Nullable BlockEntity getBlockEntity(BlockPos at) { return pos.equals(at) ? render.entity() : level.getBlockEntity(at); }
    @Override public BlockState getBlockState(BlockPos at) { return pos.equals(at) ? render.entity().getBlockState() : level.getBlockState(at); }
    @Override public FluidState getFluidState(BlockPos at) { return pos.equals(at) ? getBlockState(at).getFluidState() : level.getFluidState(at); }
    @Override public ModelData getModelData(BlockPos at) { return pos.equals(at) ? render.data() : level.getModelData(at); }
    @Override public float getShade(Direction side, boolean shade) { return level.getShade(side, shade); }
    @Override public LevelLightEngine getLightEngine() { return level.getLightEngine(); }
    @Override public int getBlockTint(BlockPos at, ColorResolver resolver) { return level.getBlockTint(at, resolver); }
    @Override public int getHeight() { return level.getHeight(); }
    @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
}
