package dev.siliconics.pocket;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.AbstractGlassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** The glass round a jump pad. It lights up piece by piece just before somebody jumps. */
final class JumpGlass extends AbstractGlassBlock {
    static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** Ticks a piece stays lit. It goes out by itself, so a ring never stays lit when its loader is broken or unloaded. */
    static final int GLOWS = 20;
    static final int LIGHT = 12;

    JumpGlass(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LIT, false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(LIT); }

    static boolean is(ServerLevel level, BlockPos at) { return level.isLoaded(at) && level.getBlockState(at).is(Pockets.JUMP_GLASS.get()); }
    static void light(ServerLevel level, BlockPos at) {
        if (!is(level, at) || level.getBlockState(at).getValue(LIT)) return;
        set(level, at, true);
        level.scheduleTick(at, Pockets.JUMP_GLASS.get(), GLOWS);
    }
    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) { if (state.getValue(LIT)) set(level, pos, false); }
    /** Only its look changes, so the blocks beside it are not told. */
    private static void set(ServerLevel level, BlockPos at, boolean lit) { level.setBlock(at, level.getBlockState(at).setValue(LIT, lit), UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE); }
}
