package dev.siliconics.energy;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.quantum.ShellBlocks;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.StateDefinition;
import dev.siliconics.mc.VoxelShape;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.IBlockState;
import org.jspecify.annotations.Nullable;

/** A store of energy whose front shows how full it is. */
public final class StoreBlock extends MachineBlock {
    /** Bars that are lit. */
    public static final PropertyInteger CHARGE = PropertyInteger.create("charge", 0, 4);

    StoreBlock(BlockProperties properties, Supplier<? extends BlockEntityType<?>> type, @Nullable VoxelShape shape) {
        super(properties, type, shape);
        registerDefaultState(getDefaultState().withProperty(CHARGE, 0).withProperty(ShellBlocks.FORMED, false));
    }

    @Override protected Set<IProperty<?>> shown() { return Set.of(CHARGE, ShellBlocks.FORMED); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(CHARGE, ShellBlocks.FORMED);
    }
}
