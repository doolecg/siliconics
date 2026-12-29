package dev.siliconics.energy;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BlockProperties;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** A block of a power bank. Its look comes from the blocks round it, so the way it faces, which older worlds have saved, means nothing. */
public final class BankBlock extends MachineBlock {
    BankBlock(BlockProperties properties, Supplier<? extends BlockEntityType<?>> type) { super(properties, type, null); }

    @Override protected void neighborChanged(IBlockState state, World level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        super.neighborChanged(state, level, pos, block, from, moved);
        if (!level.isRemote && level.getTileEntity(pos) instanceof BankEntity bank) bank.neighbourChanged();
    }

    @Override protected boolean hasAnalogOutputSignal(IBlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(IBlockState state, World level, BlockPos pos) {
        return level.getTileEntity(pos) instanceof BankEntity bank ? bank.pool().signal() : 0;
    }
}
