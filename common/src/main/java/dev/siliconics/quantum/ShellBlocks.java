package dev.siliconics.quantum;

import dev.siliconics.mc.ItemInteractionResult;
import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.core.security.Right;
import dev.siliconics.whole.CoreEntity;
import dev.siliconics.whole.Glow;
import dev.siliconics.whole.Structure;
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
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.AbstractGlassBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** What the shell of a quantum computer is made of. Every one of them opens the screen of the whole. */
public final class ShellBlocks {
    private ShellBlocks() {}

    /** Whether a cryostat or its capacitor stands in a whole computer and shows a piece of that. */
    public static final BooleanProperty FORMED = BooleanProperty.create("formed");
    /** The part of a pane in a reactor. It shows nothing, because the frames over and under it show its place. */
    public static final int HIDDEN = 43;
    /** The place of a casing or a pane in a whole shell, counted from 1 as {@link Frame#shell} does, or 0 while it stands alone. */
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, HIDDEN);

    /** Opens the computer, or says what it still needs. */
    private static InteractionResult open(Level level, BlockPos pos, Player player) {
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        Cryostat c = Frame.near(level, pos);
        if (c == null && (Object) Structure.near(level, pos) instanceof CoreEntity whole) whole.use(p);
        else if (c == null) p.displayClientMessage(Text.of("frame.no_cryostat"), true);
        else if ((Object) c.fault() instanceof Frame.Fault f) p.displayClientMessage(f.text(), true);
        else c.open(p);
        return InteractionResult.SUCCESS;
    }

    /** While the shell is open a held block is placed against it, since that is how it gets built. */
    private static ItemInteractionResult hold(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand) {
        boolean formed = state.hasProperty(PART) ? state.getValue(PART) != 0 : state.getValue(MachineBlock.LIT);
        return !formed && stack.getItem() instanceof BlockItem ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION : pour(stack, level, pos, player, hand);
    }

    /** A held bucket of water goes into the cooling tank of the computer. */
    private static ItemInteractionResult pour(ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (Cryostat.holdsWater(stack) == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!(player instanceof ServerPlayer p)) return ItemInteractionResult.SUCCESS;
        Cryostat c = Frame.near(level, pos);
        if (c == null || !c.formed()) { open(level, pos, player); return ItemInteractionResult.SUCCESS; }
        if (!c.allows(p, Right.MANAGE)) { p.displayClientMessage(Text.of("refused.manage"), true); return ItemInteractionResult.SUCCESS; }
        ItemStack left = c.pour(stack);
        if (left == null) p.displayClientMessage(Text.of("quantum.coolant_full"), true);
        else player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, left));
        return ItemInteractionResult.SUCCESS;
    }

    /** Copied or pushed out of a shell. If it still belongs to one, the cryostat gives it its place back. */
    private static void placed(BlockState state, Level level, BlockPos pos, BlockState old) {
        if (old.is(state.getBlock())) return;
        if (state.getValue(PART) != 0) level.setBlock(pos, state.getBlock().defaultBlockState(), 2);
        Frame.changed(level, pos);
    }

    public static final class Casing extends Block implements dev.siliconics.mc.Interactive {
        @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
            return interact(state, level, pos, player, hand, hit);
        }
        Casing(Properties properties) { super(properties); registerDefaultState(defaultBlockState().setValue(PART, 0).setValue(MachineBlock.LIT, false).setValue(Glow.WARN, false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(PART, MachineBlock.LIT, Glow.WARN); }
        @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) { placed(state, level, pos, old); }
        @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
            super.onRemove(state, level, pos, now, moved);
            if (!state.is(now.getBlock()) && level instanceof ServerLevel server) { Frame.changed(server, pos); }
        }
        @Override public ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) { return hold(stack, state, level, pos, player, hand); }
        @Override public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) { return open(level, pos, player); }
        // A piece of the model does not fill its block, so it hides no side of its neighbours and leaves no dark corners on them.
        @Override public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) { return state.getValue(PART) == 0 ? Shapes.block() : Shapes.empty(); }
        @Override public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return state.getValue(PART) == 0 ? super.getShadeBrightness(state, level, pos) : 1; }
    }

    public static final class Glass extends AbstractGlassBlock implements dev.siliconics.mc.Interactive {
        @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
            return interact(state, level, pos, player, hand, hit);
        }
        Glass(Properties properties) { super(properties); registerDefaultState(defaultBlockState().setValue(PART, 0).setValue(MachineBlock.LIT, false).setValue(Glow.WARN, false)); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(PART, MachineBlock.LIT, Glow.WARN); }
        @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
            placed(state, level, pos, old);
            if (!old.is(this)) Structure.changed(level, pos);
        }
        @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
            super.onRemove(state, level, pos, now, moved);
            if (!state.is(now.getBlock()) && level instanceof ServerLevel server) { Frame.changed(server, pos); Structure.changed(server, pos); }
        }
        @Override public ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) { return hold(stack, state, level, pos, player, hand); }
        @Override public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) { return open(level, pos, player); }
    }

    public static final class Port extends MachineBlock {
        Port(Properties properties, Supplier<? extends BlockEntityType<?>> type) { super(properties, type, false, null); }
        @Override public ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) { return hold(stack, state, level, pos, player, hand); }
        @Override public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) { return open(level, pos, player); }
    }
}
