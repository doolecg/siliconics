package dev.siliconics.forge;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

/** A cauldron as a tank of one bucket, moved whole. Later versions of the loader bring this themselves. */
final class CauldronTank implements IFluidHandler {
    private static final int BUCKET = 1_000;
    private final Level level;
    private final BlockPos pos;

    CauldronTank(Level level, BlockPos pos) {
        this.level = level;
        this.pos = pos;
    }

    static boolean is(BlockState state) { return state.is(Blocks.CAULDRON) || state.is(Blocks.WATER_CAULDRON) || state.is(Blocks.LAVA_CAULDRON); }

    private FluidStack held() {
        BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.LAVA_CAULDRON)) return new FluidStack(Fluids.LAVA, BUCKET);
        if (state.is(Blocks.WATER_CAULDRON)) return new FluidStack(Fluids.WATER, state.getValue(LayeredCauldronBlock.LEVEL) * BUCKET / LayeredCauldronBlock.MAX_FILL_LEVEL);
        return FluidStack.EMPTY;
    }

    @Override public int getTanks() { return 1; }
    @Override public FluidStack getFluidInTank(int tank) { return held(); }
    @Override public int getTankCapacity(int tank) { return BUCKET; }
    @Override public boolean isFluidValid(int tank, FluidStack fluid) { return full(fluid.getFluid()) != null && !fluid.hasTag(); }

    private static BlockState full(Fluid fluid) {
        if (fluid == Fluids.LAVA) return Blocks.LAVA_CAULDRON.defaultBlockState();
        return fluid == Fluids.WATER ? Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, LayeredCauldronBlock.MAX_FILL_LEVEL) : null;
    }

    @Override public int fill(FluidStack fluid, FluidAction action) {
        if (fluid.getAmount() < BUCKET || !isFluidValid(0, fluid) || !level.getBlockState(pos).is(Blocks.CAULDRON)) return 0;
        if (action.execute()) level.setBlock(pos, full(fluid.getFluid()), Block.UPDATE_ALL);
        return BUCKET;
    }

    @Override public FluidStack drain(FluidStack wanted, FluidAction action) {
        return wanted.isFluidEqual(held()) ? drain(wanted.getAmount(), action) : FluidStack.EMPTY;
    }

    @Override public FluidStack drain(int most, FluidAction action) {
        FluidStack held = held();
        if (most < BUCKET || held.getAmount() < BUCKET) return FluidStack.EMPTY;
        if (action.execute()) level.setBlock(pos, Blocks.CAULDRON.defaultBlockState(), Block.UPDATE_ALL);
        return held;
    }
}
