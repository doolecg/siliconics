package dev.siliconics.mc;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidBlock;

/** Taking a spring out of the world and putting one there, with the blocks of the game and of Forge. */
public final class Liquids {
    private Liquids() {}
    public static boolean canPickUp(World level, BlockPos at, IBlockState s) { return s.getBlock() instanceof IFluidBlock f ? f.canDrain(level, at) : s.getBlock() instanceof BlockLiquid && s.getValue(BlockLiquid.LEVEL) == 0; }
    public static boolean pickUp(World level, BlockPos at, IBlockState s) {
        if (!canPickUp(level, at, s)) return false;
        if (s.getBlock() instanceof IFluidBlock f) { FluidStack out = f.drain(level, at, true); return out != null && out.amount >= 1000; }
        return level.setBlockState(at, Blocks.AIR.getDefaultState(), 11);
    }
    public static boolean canPour(World level, BlockPos at, Fluid fluid) {
        var f = fluid.forge();
        if (f == null || f.getBlock() == null) return false;
        IBlockState s = level.getBlockState(at);
        return !s.getMaterial().isSolid() || s.getBlock().isReplaceable(level, at);
    }
    public static boolean pour(World level, BlockPos at, Fluid fluid) {
        if (!canPour(level, at, fluid)) return false;
        var stack = new FluidStack(fluid.forge(), 1000);
        // Water boils away in the Nether, which counts as poured, as it does from a bucket.
        if (level.provider.doesWaterVaporize() && fluid.forge().doesVaporize(stack)) { fluid.forge().vaporize(null, level, at, stack); return true; }
        IBlockState s = level.getBlockState(at);
        if (!s.getMaterial().isLiquid() && !States.isAir(s)) level.destroyBlock(at, true);
        // The block that flows, not the one that rests, so that it spreads at once.
        Block block = fluid == Fluids.WATER ? Blocks.FLOWING_WATER : fluid == Fluids.LAVA ? Blocks.FLOWING_LAVA : fluid.forge().getBlock();
        return level.setBlockState(at, block.getDefaultState(), 11);
    }
}
