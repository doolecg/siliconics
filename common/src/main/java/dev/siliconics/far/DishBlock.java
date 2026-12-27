package dev.siliconics.far;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.security.Protection;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** A dish on a mast, two blocks tall. The lower block holds everything. The upper block is the antenna. */
public final class DishBlock extends MachineBlock {
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    /** Where the antenna points, in sixteenths of a turn clockwise from north. */
    public static final IntegerProperty TURN = IntegerProperty.create("turn", 0, 15);
    /** Where the cabinet on the foot ends, in sixteenths of a block. */
    static final double CABINET_TOP = 10;
    // The cabinet is given by the plate that wires plug into, which lies a little inside its frame.
    private static final VoxelShape FOOT = Shapes.or(Block.box(3, 0, 3, 13, 2, 13), Block.box(3.5, 2, 3.5, 12.5, CABINET_TOP, 12.5), Block.box(4, CABINET_TOP, 4, 12, 10.6, 12),
            Block.box(6, 2, 6, 10, 14, 10), Block.box(5.4, 14, 5.4, 10.6, 16, 10.6));
    private static final VoxelShape HEAD = Block.box(1, 0, 1, 15, 15, 15);

    DishBlock(Properties properties, Supplier<? extends BlockEntityType<?>> type) {
        super(properties, type, false, null);
        registerDefaultState(defaultBlockState().setValue(HALF, DoubleBlockHalf.LOWER).setValue(TURN, 0));
    }

    private static boolean lower(BlockState state) { return state.getValue(HALF) == DoubleBlockHalf.LOWER; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(HALF, TURN);
    }
    @Override public @Nullable BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockPos above = c.getClickedPos().above();
        return above.getY() < c.getLevel().getMaxY() && c.getLevel().getBlockState(above).canBeReplaced(c) ? defaultBlockState() : null;
    }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext context) { return lower(s) ? FOOT : HEAD; }
    @Override public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return lower(state) ? super.newBlockEntity(pos, state) : null; }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        super.setPlacedBy(level, pos, state, by, stack);
        level.setBlockAndUpdate(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER));
    }

    // Either half goes when the other does. Only the lower half has loot, so one dish drops.
    @Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction towards, BlockPos other, BlockState otherState, RandomSource random) {
        if (towards == (lower(state) ? Direction.UP : Direction.DOWN) && !(otherState.is(this) && otherState.getValue(HALF) != state.getValue(HALF))) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, level, ticks, pos, towards, other, otherState, random);
    }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // In creative mode the lower half would drop itself when the upper one is broken.
        if (!level.isClientSide() && player.preventsBlockDrops() && !lower(state) && level.getBlockState(pos.below()).is(this)) level.setBlock(pos.below(), Blocks.AIR.defaultBlockState(), 35);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, ItemStack tool, boolean willHarvest, FluidState fluid) {
        // The upper half holds no block entity, so protection is checked on the lower half.
        if (!level.isClientSide() && !lower(state) && player instanceof ServerPlayer p
                && level.getBlockEntity(pos.below()) instanceof MachineEntity m && !Protection.mayBreak(p, m)) {
            p.sendOverlayMessage(Component.translatable("siliconics.refused.rewire"));
            level.sendBlockUpdated(pos, state, state, 3);
            return false;
        }
        return super.onDestroyedByPlayer(state, level, pos, player, tool, willHarvest, fluid);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        BlockPos at = lower(state) ? pos : pos.below();
        return super.useWithoutItem(level.getBlockState(at), level, at, player, hit);
    }
}
