package dev.siliconics.pocket;

import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.BlockStateProperties;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.RandomSource;
import dev.siliconics.mc.StateDefinition;
import dev.siliconics.mc.States;
import dev.siliconics.mc.TransparentBlock;
import net.minecraft.block.Block;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

/** The glass round a jump pad. It lights up piece by piece just before somebody jumps. */
final class JumpGlass extends TransparentBlock {
    static final PropertyBool LIT = BlockStateProperties.LIT;
    /** Ticks a piece stays lit. It goes out by itself, so a ring never stays lit when its loader is broken or unloaded. */
    static final int GLOWS = 20;
    static final int LIGHT = 12;

    JumpGlass(BlockProperties properties) {
        super(properties);
        registerDefaultState(getDefaultState().withProperty(LIT, false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> builder) { builder.add(LIT); }

    static boolean is(WorldServer level, BlockPos at) { return level.isBlockLoaded(at) && States.is(level.getBlockState(at), Pockets.JUMP_GLASS.get()); }
    static void light(WorldServer level, BlockPos at) {
        if (!is(level, at) || level.getBlockState(at).getValue(LIT)) return;
        set(level, at, true);
        Levels.scheduleTick(level, at, Pockets.JUMP_GLASS.get(), GLOWS);
    }
    @Override protected void tick(IBlockState state, WorldServer level, BlockPos pos, RandomSource random) { if (state.getValue(LIT)) set(level, pos, false); }
    /** Only its look changes, so the blocks beside it are not told. */
    private static void set(WorldServer level, BlockPos at, boolean lit) { level.setBlockState(at, level.getBlockState(at).withProperty(LIT, lit), 2 | 16); }
}
