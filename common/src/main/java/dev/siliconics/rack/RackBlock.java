package dev.siliconics.rack;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.security.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** The two blocks of a server rack. The lower one holds the units. Neither half stands without the other. */
public final class RackBlock extends MachineBlock {
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    RackBlock(Properties properties) {
        super(properties, () -> Rack.ENTITY.get(), false, null);
        registerDefaultState(defaultBlockState().setValue(HALF, DoubleBlockHalf.LOWER));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(HALF);
    }

    @Override public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new RackEntity(pos, state) : new RackTopEntity(pos, state);
    }

    @Override public @Nullable BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockPos pos = c.getClickedPos();
        return pos.getY() < c.getLevel().getMaxY() && c.getLevel().getBlockState(pos.above()).canBeReplaced(c) ? super.getStateForPlacement(c) : null;
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), 3);
        super.setPlacedBy(level, pos, state, by, stack);
    }

    @Override protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction to, BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
        DoubleBlockHalf half = state.getValue(HALF);
        Direction other = half == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN;
        if (to == other && !(neighbour.is(this) && neighbour.getValue(HALF) != half)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, level, ticks, pos, to, neighbourPos, neighbour, random);
    }

    /** Breaking the upper half breaks the lower one, which holds everything, and the other half follows by itself. */
    @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, ItemStack tool, boolean willHarvest, FluidState fluid) {
        if (state.getValue(HALF) == DoubleBlockHalf.LOWER || !(level.getBlockEntity(pos.below()) instanceof RackEntity rack)) {
            return super.onDestroyedByPlayer(state, level, pos, player, tool, willHarvest, fluid);
        }
        if (player instanceof ServerPlayer p && !Protection.mayBreak(p, rack)) {
            p.sendOverlayMessage(Component.translatable("siliconics.refused.rewire"));
            level.sendBlockUpdated(pos, state, state, 3);
            return false;
        }
        if (level instanceof ServerLevel server) server.destroyBlock(pos.below(), !player.isCreative(), player);
        return true;
    }

    /** The rack one of whose halves is here, or null. */
    static @Nullable RackEntity rack(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof RackBlock ? rack(level, pos, state) : null;
    }
    private static @Nullable RackEntity rack(Level level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below()) instanceof RackEntity rack ? rack : null;
    }
    /** The rack unit a click landed on. */
    private static int place(RackEntity rack, BlockHitResult hit) { return RackEntity.unitAt(hit.getLocation().y - rack.getBlockPos().getY()); }

    @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (UnitType.of(stack) == null) return InteractionResult.TRY_WITH_EMPTY_HAND;
        RackEntity rack = rack(level, pos, state);
        if (rack == null) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) {
            String problem = rack.fit(p, stack, place(rack, hit));
            if (problem != null) p.sendOverlayMessage(Component.translatable(problem));
        }
        return InteractionResult.SUCCESS;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        RackEntity rack = rack(level, pos, state);
        if (rack == null) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) {
            if (!player.isShiftKeyDown()) rack.openAt(p, place(rack, hit));
            else {
                String problem = rack.take(p, place(rack, hit));
                if (problem != null) p.sendOverlayMessage(Component.translatable(problem));
            }
        }
        return InteractionResult.SUCCESS;
    }
}
