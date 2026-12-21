package dev.siliconics.quantum;

import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.core.security.Right;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/** What the shell of a quantum computer is made of. Every one of them opens the screen of the whole. */
public final class ShellBlocks {
    private ShellBlocks() {}

    public static final BooleanProperty FORMED = BooleanProperty.create("formed");

    /** Opens the computer, or says what it still needs. */
    private static InteractionResult use(Level level, BlockPos pos, Player player) {
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        Cryostat c = Frame.near(level, pos);
        if (c == null) p.sendOverlayMessage(Text.of("frame.no_cryostat"));
        else if (c.fault() instanceof Frame.Fault f) p.sendOverlayMessage(f.text());
        else c.open(p);
        return InteractionResult.SUCCESS;
    }

    /** While the shell is open a held block is placed against it, since that is how it gets built. */
    private static InteractionResult hold(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand) {
        boolean formed = state.getValue(state.hasProperty(FORMED) ? FORMED : MachineBlock.LIT);
        return !formed && stack.getItem() instanceof BlockItem ? InteractionResult.PASS : pour(stack, level, pos, player, hand);
    }

    /** A held bucket of water goes into the cooling tank of the computer. */
    private static InteractionResult pour(ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (Cryostat.holdsWater(stack) == null) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        Cryostat c = Frame.near(level, pos);
        if (c == null || !c.formed()) return use(level, pos, player);
        if (!c.allows(p, Right.MANAGE)) { p.sendOverlayMessage(Text.of("refused.manage")); return InteractionResult.SUCCESS; }
        ItemStack left = c.pour(stack);
        if (left == null) p.sendOverlayMessage(Text.of("quantum.coolant_full"));
        else player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, left));
        return InteractionResult.SUCCESS;
    }

    public static final class Casing extends Block {
        Casing(Properties properties) { super(properties); registerDefaultState(defaultBlockState().setValue(FORMED, false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FORMED); }
        @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) { if (!old.is(this)) Frame.changed(level, pos); }
        @Override protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) { Frame.changed(level, pos); }
        @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) { return hold(stack, state, level, pos, player, hand); }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) { return use(level, pos, player); }
    }

    public static final class Glass extends TransparentBlock {
        Glass(Properties properties) { super(properties); registerDefaultState(defaultBlockState().setValue(FORMED, false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FORMED); }
        @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) { if (!old.is(this)) Frame.changed(level, pos); }
        @Override protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) { Frame.changed(level, pos); }
        @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) { return hold(stack, state, level, pos, player, hand); }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) { return use(level, pos, player); }
    }

    public static final class Port extends MachineBlock {
        Port(Properties properties, Supplier<? extends BlockEntityType<?>> type) { super(properties, type, false, null); }
        @Override protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) { return hold(stack, state, level, pos, player, hand); }
        @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) { return use(level, pos, player); }
    }
}
