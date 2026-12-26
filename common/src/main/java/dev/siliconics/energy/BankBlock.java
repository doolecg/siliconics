package dev.siliconics.energy;

import dev.siliconics.block.MachineBlock;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;
import org.jspecify.annotations.Nullable;

/** A block of a power bank. Its look comes from the blocks round it, so the way it faces, which older worlds have saved, means nothing. */
public final class BankBlock extends MachineBlock {
    BankBlock(Properties properties, Supplier<? extends BlockEntityType<?>> type) { super(properties, type, true, null); }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean moved) {
        super.neighborChanged(state, level, pos, block, orientation, moved);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof BankEntity bank) bank.neighbourChanged();
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction side) {
        return level.getBlockEntity(pos) instanceof BankEntity bank ? bank.pool().signal() : 0;
    }
}
