package dev.siliconics.mc;

import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;

/** A kind of block entity: how one is made, and for which blocks. */
public final class BlockEntityType<E extends TileEntity> {
    @FunctionalInterface public interface Factory<E extends TileEntity> { E create(BlockPos pos, IBlockState state); }
    private final Factory<E> make;
    private final Set<Block> blocks;
    public BlockEntityType(Factory<E> make, Block... blocks) { this.make = make; this.blocks = Set.of(blocks); }
    public E create(BlockPos pos, IBlockState state) { return make.create(pos, state); }
    public Set<Block> blocks() { return blocks; }
}
