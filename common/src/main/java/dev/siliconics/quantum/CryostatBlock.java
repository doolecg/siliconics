package dev.siliconics.quantum;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.whole.Glow;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** A machine two blocks tall. The lower block holds everything and draws the whole of it. */
public final class CryostatBlock extends MachineBlock {
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    CryostatBlock(Properties properties, Supplier<? extends BlockEntityType<?>> type) {
        super(properties, type, true, null);
        registerDefaultState(defaultBlockState().setValue(HALF, DoubleBlockHalf.LOWER).setValue(ShellBlocks.FORMED, false).setValue(Glow.WARN, false));
    }

    private static boolean upper(BlockState state) { return state.getValue(HALF) == DoubleBlockHalf.UPPER; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(HALF, ShellBlocks.FORMED, Glow.WARN);
    }

    @Override public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        Level level = context.getLevel();
        return pos.getY() < level.getMaxY() && level.getBlockState(pos.above()).canBeReplaced(context) ? super.getStateForPlacement(context) : null;
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), 3);
        super.setPlacedBy(level, pos, state, by, stack);
    }

    @Override public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return upper(state) ? null : super.newBlockEntity(pos, state); }

    @Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction toNeighbour,
                                               BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
        Direction other = upper(state) ? Direction.DOWN : Direction.UP;
        if (toNeighbour == other && !(neighbour.is(this) && neighbour.getValue(HALF) != state.getValue(HALF))) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, level, ticks, pos, toNeighbour, neighbourPos, neighbour, random);
    }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // In creative mode nothing drops, so the lower block has to go before the update would drop it.
        if (!level.isClientSide() && player.preventsBlockDrops() && upper(state) && level.getBlockState(pos.below()).is(this)) {
            level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), 35);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /** The capacitor and the shell are built against it, so a held block is placed and does not open its screen. */
    @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return stack.getItem() instanceof BlockItem ? InteractionResult.PASS : super.useItemOn(stack, state, level, pos, player, hand, hit);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos main = upper(state) ? pos.below() : pos;
        BlockState at = level.getBlockState(main);
        return at.is(this) && !upper(at) ? super.useWithoutItem(at, level, main, player, hit) : InteractionResult.PASS;
    }
}
