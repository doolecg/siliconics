package dev.siliconics.mc;

import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;

public abstract class HorizontalDirectionalBlock extends BaseBlock {
    public static final PropertyDirection FACING = BlockHorizontal.FACING;
    protected HorizontalDirectionalBlock(BlockProperties properties) { super(properties); }
    @Override protected IBlockState rotate(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected IBlockState mirror(IBlockState s, Mirror m) { return rotate(s, m.toRotation(s.getValue(FACING))); }
}
