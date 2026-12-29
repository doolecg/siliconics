package dev.siliconics.terminal;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.mc.BlockEntityType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/** A monitor that stands on a desk. Its cable goes in at the back. */
abstract class DeskEntity extends MachineEntity {
    DeskEntity(BlockEntityType<?> type, BlockPos pos, IBlockState state) { super(type, pos, state); }

    @Override public EnumFacing port() { return getBlockState().getValue(MachineBlock.FACING).getOpposite(); }
}
