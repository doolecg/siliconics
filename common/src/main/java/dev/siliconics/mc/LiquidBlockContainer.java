package dev.siliconics.mc;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

/** A block that says itself whether a liquid may take its place. */
public interface LiquidBlockContainer {
    boolean canPlaceLiquid(@Nullable EntityPlayer player, IBlockAccess level, BlockPos pos, IBlockState state, Fluid fluid);
    boolean placeLiquid(World level, BlockPos pos, IBlockState state, FluidState fluid);
}
