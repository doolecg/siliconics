package dev.siliconics.terminal;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A monitor that stands on a desk. Its cable goes in at the back. */
abstract class DeskEntity extends MachineEntity {
    DeskEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override public Direction port() { return getBlockState().getValue(MachineBlock.FACING).getOpposite(); }
}
