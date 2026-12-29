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
import dev.siliconics.mc.EntityBlock;
import dev.siliconics.mc.HolderLookup;
import dev.siliconics.mc.States;
import dev.siliconics.mc.Tiles;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import org.jspecify.annotations.Nullable;

/** The blocks of one moment of a scene, as the block models see a world. */
final class SceneWorld implements IBlockAccess {
    final Map<BlockPos, IBlockState> states = new LinkedHashMap<>();
    private final Map<BlockPos, TileEntity> entities = new HashMap<>();
    /** When each block that is new in this step comes into view, in ticks after the step began. */
    private final Map<BlockPos, Integer> arrivals = new HashMap<>();
    private static final int FALL = 6;

    /** @param before what was in view until now, or null to have nothing arrive */
    SceneWorld(GuideScene.Frame frame, GuideScene.@Nullable Frame before, HolderLookup.Provider registries) {
        for (GuideScene.Cube cube : frame.cubes()) {
            states.put(cube.at(), cube.state());
            if (!cube.parts().isEmpty()) {
                // Parts are read as a client reads them from the server.
                NBTTagCompound tag = cube.data() == null ? new NBTTagCompound() : cube.data().copy();
                cube.parts().forEach((side, kind) -> {
                    if (PartKind.byId(kind) == null) return;
                    NBTTagCompound part = tag.getCompoundTag("part_" + side.getName());
                    part.setString("kind", kind);
                    tag.setTag("part_" + side.getName(), part);
                });
                load(cable(cube.at()), tag, registries);
            } else if (cube.data() != null && cube.state().getBlock() instanceof EntityBlock block) {
                TileEntity entity = block.newBlockEntity(cube.at(), cube.state());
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
                states.putIfAbsent(at, Tiles.getBlockState(entity));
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

    private static void load(TileEntity entity, NBTTagCompound tag, HolderLookup.Provider registries) {
        Tiles.loadWithComponents(entity, tag, registries);
    }

    private CableEntity cable(BlockPos at) {
        return (CableEntity) entities.computeIfAbsent(at, p -> new CableEntity(p, Cables.BLOCK.get().getDefaultState()));
    }

    @Override public @Nullable TileEntity getTileEntity(BlockPos pos) { return entities.get(pos); }
    @Override public IBlockState getBlockState(BlockPos pos) { return states.getOrDefault(pos, Blocks.AIR.getDefaultState()); }
    @Override public boolean isAirBlock(BlockPos pos) { return States.isAir(getBlockState(pos)); }
    /** In full light, as if the scene stood in the sun. */
    @Override public int getCombinedLight(BlockPos pos, int least) { return 0xF000F0; }
    @Override public Biome getBiome(BlockPos pos) { return Biomes.PLAINS; }
    @Override public int getStrongPower(BlockPos pos, EnumFacing side) { return 0; }
    @Override public WorldType getWorldType() { return WorldType.DEFAULT; }
    @Override public boolean isSideSolid(BlockPos pos, EnumFacing side, boolean otherwise) { return getBlockState(pos).isSideSolid(this, pos, side); }
}
