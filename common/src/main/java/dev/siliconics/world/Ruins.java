package dev.siliconics.world;

import com.mojang.serialization.MapCodec;
import dev.siliconics.Reg;
import dev.siliconics.block.MachineBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * The wreckage that only ruins hold. What it drops, the ruins themselves and their chests are data, written by
 * {@code tools/data/features/world.py}.
 */
public final class Ruins {
    public static final Reg.Entry<Block> RUINED_CASING = Reg.block("ruined_casing", Block::new, MachineBlock::steel);
    public static final Reg.Entry<Wreck> RUINED_RACK = Reg.block("ruined_rack", Wreck::new, MachineBlock::steel);
    public static final Reg.Entry<Wreck> CRACKED_SCREEN = Reg.block("cracked_screen", Wreck::new, MachineBlock::steel);

    private Ruins() {}

    public static void register() {}

    /** A dead machine that still has a front. */
    public static final class Wreck extends HorizontalDirectionalBlock {
        private static final MapCodec<Wreck> CODEC = simpleCodec(Wreck::new);

        @Override protected MapCodec<Wreck> codec() { return CODEC; }

        public Wreck(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING); }
        @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
    }
}
