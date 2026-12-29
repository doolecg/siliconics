package dev.siliconics.mc;

import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

public interface EntityBlock {
    @Nullable TileEntity newBlockEntity(BlockPos pos, IBlockState state);
}
