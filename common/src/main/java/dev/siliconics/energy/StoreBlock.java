package dev.siliconics.energy;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.quantum.ShellBlocks;
import java.util.function.Supplier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** A store of energy whose front shows how full it is. */
public final class StoreBlock extends MachineBlock {
    /** Bars that are lit. */
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 4);

    StoreBlock(Properties properties, Supplier<? extends BlockEntityType<?>> type, @Nullable VoxelShape shape) {
        super(properties, type, true, shape);
        registerDefaultState(defaultBlockState().setValue(CHARGE, 0).setValue(ShellBlocks.FORMED, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(CHARGE, ShellBlocks.FORMED);
    }
}
