package dev.siliconics.whole;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.quantum.ShellBlocks;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The block a structure is built round. It shows its piece of the model while the structure is whole, and is lit while that runs. */
public final class CoreBlock extends MachineBlock {
    public final Structure structure;
    private final VoxelShape[] shapes = new VoxelShape[4];

    CoreBlock(Properties properties, Structure structure, Supplier<? extends BlockEntityType<?>> type) {
        super(properties, type, true, null);
        this.structure = structure;
        registerDefaultState(defaultBlockState().setValue(ShellBlocks.FORMED, false).setValue(Glow.WARN, false));
        for (int q = 0; q < 4; q++) shapes[q] = FrameBlock.shape(structure.plan.core(), q);
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(ShellBlocks.FORMED, Glow.WARN); }

    /** The structure is built against it, so a held block is placed and does not ask what is missing. */
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (player instanceof ServerPlayer p && level.getBlockEntity(pos) instanceof CoreEntity c && c.take(p, stack)) return ItemInteractionResult.SUCCESS;
        return stack.getItem() instanceof BlockItem ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION : super.useItemOn(stack, state, level, pos, player, hand, hit);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer p && level.getBlockEntity(pos) instanceof CoreEntity c) c.use(p);
        return InteractionResult.SUCCESS;
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(ShellBlocks.FORMED) ? shapes[Structure.quarters(state.getValue(FACING))] : Shapes.block();
    }
    @Override protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) { return state.getValue(ShellBlocks.FORMED) ? Shapes.empty() : Shapes.block(); }
    @Override protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return state.getValue(ShellBlocks.FORMED) ? 1 : super.getShadeBrightness(state, level, pos); }
}
