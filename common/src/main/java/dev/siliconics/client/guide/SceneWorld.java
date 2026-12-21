package dev.siliconics.client.guide;

import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Cables;
import dev.siliconics.cable.PartKind;
import dev.siliconics.cable.Strand;
import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import dev.siliconics.core.cable.Curve;
import dev.siliconics.core.cable.Route;
import dev.siliconics.guide.GuideScene;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

/** The blocks of one moment of a scene, as the block models see a world. */
final class SceneWorld implements BlockAndTintGetter {
    final Map<BlockPos, BlockState> states = new LinkedHashMap<>();
    private final Map<BlockPos, BlockEntity> entities = new HashMap<>();
    /** When each block that is new in this step comes into view, in ticks after the step began. */
    private final Map<BlockPos, Integer> arrivals = new HashMap<>();
    private static final int FALL = 6;

    /** @param before what was in view until now, or null to have nothing arrive */
    SceneWorld(GuideScene.Frame frame, GuideScene.@Nullable Frame before, HolderLookup.Provider registries) {
        for (GuideScene.Cube cube : frame.cubes()) {
            states.put(cube.at(), cube.state());
            if (!cube.parts().isEmpty()) {
                // Parts are read as a client reads them from the server.
                CompoundTag tag = cube.data() == null ? new CompoundTag() : cube.data().copy();
                cube.parts().forEach((side, kind) -> {
                    if (PartKind.byId(kind) == null) return;
                    CompoundTag part = tag.getCompound("part_" + side.getName());
                    part.putString("kind", kind);
                    tag.put("part_" + side.getName(), part);
                });
                load(cable(cube.at()), tag, registries);
            } else if (cube.data() != null && cube.state().getBlock() instanceof EntityBlock block) {
                BlockEntity entity = block.newBlockEntity(cube.at(), cube.state());
                if (entity != null) {
                    load(entity, cube.data(), registries);
                    entities.put(cube.at(), entity);
                }
            }
        }
        int run = 0;
        for (GuideScene.Wire wire : frame.wires()) {
            Route route = wire.route();
            run++;
            for (int i = 0; i < wire.cells().size(); i++) {
                BlockPos at = wire.cells().get(i);
                CableEntity entity = cable(at);
                entity.strands().add(new Strand(run, wire.type(), wire.colour(), wire.place(), Curve.ways(route, i, (cell, side) -> depth(entity, cell, side)), 0));
                states.putIfAbsent(at, entity.getBlockState());
            }
        }
        if (before != null) arrive(frame, before);
    }

    private void arrive(GuideScene.Frame now, GuideScene.Frame before) {
        Set<BlockPos> there = new HashSet<>();
        before.cubes().forEach(c -> there.add(c.at()));
        before.wires().forEach(w -> there.addAll(w.cells()));
        int blocks = 0;
        for (GuideScene.Cube c : now.cubes()) if (!there.contains(c.at())) arrivals.putIfAbsent(c.at(), Math.min(blocks++, 20));
        // A cable comes in along its length, from its first end to its last.
        for (GuideScene.Wire w : now.wires()) for (int i = 0; i < w.cells().size(); i++) if (!there.contains(w.cells().get(i))) arrivals.putIfAbsent(w.cells().get(i), 4 + i * 3);
    }

    /** How far above its place a block is drawn at this time of the step, or a negative number while it is not there yet. */
    float height(BlockPos at, float time) {
        Integer from = arrivals.get(at);
        if (from == null) return 0;
        if (time < from) return -1;
        if (entities.get(at) instanceof CableEntity) return 0;
        float left = 1 - Math.min(1, (time - from) / FALL);
        return left * left * 0.8f;
    }

    private static double depth(CableEntity entity, Cell cell, Side side) {
        var part = entity.part(side);
        return part == null || !cell.equals(entity.cell()) ? 0 : CableEntity.depth(part);
    }

    private static void load(BlockEntity entity, CompoundTag tag, HolderLookup.Provider registries) {
        entity.loadWithComponents(tag, registries);
    }

    private CableEntity cable(BlockPos at) {
        return (CableEntity) entities.computeIfAbsent(at, p -> new CableEntity(p, Cables.BLOCK.get().defaultBlockState()));
    }

    @Override public @Nullable BlockEntity getBlockEntity(BlockPos pos) { return entities.get(pos); }
    @Override public BlockState getBlockState(BlockPos pos) { return states.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
    @Override public FluidState getFluidState(BlockPos pos) { return Fluids.EMPTY.defaultFluidState(); }
    @Override public int getHeight() { return 32; }
    @Override public int getMinBuildHeight() { return 0; }
    /** The shading of the overworld, so that blocks look as they do in a world under the sky. */
    @Override public float getShade(Direction side, boolean shade) {
        if (!shade) return 1;
        return switch (side) {
            case DOWN -> 0.5f;
            case UP -> 1;
            case NORTH, SOUTH -> 0.8f;
            case WEST, EAST -> 0.6f;
        };
    }
    /** Without block or sky light of its own: {@link #getBrightness} gives every place full light. */
    private final LevelLightEngine light = new LevelLightEngine(new LightChunkGetter() {
        @Override public @Nullable LightChunk getChunkForLighting(int x, int z) { return null; }
        @Override public BlockGetter getLevel() { return SceneWorld.this; }
    }, false, false);
    @Override public LevelLightEngine getLightEngine() { return light; }
    /** In full light, as if the scene stood in the sun. */
    @Override public int getBrightness(LightLayer layer, BlockPos pos) { return 15; }
    @Override public int getRawBrightness(BlockPos pos, int darkening) { return 15; }
    @Override public int getBlockTint(BlockPos pos, ColorResolver color) { return -1; }
}
