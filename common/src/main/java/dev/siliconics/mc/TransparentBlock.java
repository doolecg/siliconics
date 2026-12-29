package dev.siliconics.mc;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;

/** A block that hides the sides it shares with its own kind. */
public class TransparentBlock extends BaseBlock {
    public TransparentBlock(BlockProperties properties) { super(properties); }
    @Override protected boolean skipRendering(IBlockState state, IBlockState beside, EnumFacing side) { return beside.getBlock() == this; }
}
