package dev.siliconics.forge.client;

import dev.siliconics.cable.CableEntity;
import dev.siliconics.forge.ForgePlatform;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import org.jspecify.annotations.Nullable;

/** The world as the block over a cable sees it: with that block, and the block entity it brought, in the place of the cable. */
record CoverView(IBlockAccess level, BlockPos pos, IBlockState cover, @Nullable TileEntity entity) implements IBlockAccess {
    static IBlockAccess at(IBlockAccess level, BlockPos pos, IBlockState cover) {
        return new CoverView(level, pos, cover, level.getTileEntity(pos) instanceof CableEntity cable && cable.coverModel() instanceof ForgePlatform.Cover own ? own.entity() : null);
    }

    @Override public @Nullable TileEntity getTileEntity(BlockPos at) { return pos.equals(at) ? entity : level.getTileEntity(at); }
    @Override public IBlockState getBlockState(BlockPos at) { return pos.equals(at) ? cover : level.getBlockState(at); }
    @Override public int getCombinedLight(BlockPos at, int light) { return level.getCombinedLight(at, light); }
    @Override public boolean isAirBlock(BlockPos at) { return !pos.equals(at) && level.isAirBlock(at); }
    @Override public Biome getBiome(BlockPos at) { return level.getBiome(at); }
    @Override public int getStrongPower(BlockPos at, EnumFacing side) { return level.getStrongPower(at, side); }
    @Override public WorldType getWorldType() { return level.getWorldType(); }
    @Override public boolean isSideSolid(BlockPos at, EnumFacing side, boolean or) { return pos.equals(at) ? cover.isSideSolid(this, at, side) : level.isSideSolid(at, side, or); }
}
