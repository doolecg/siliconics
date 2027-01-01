package dev.siliconics.mc;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A block that is used with and without a stack, as on newer versions. This version has one method for both, so the block hands it
 * to {@link #interact}.
 */
public interface Interactive {
    default ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    default InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) { return InteractionResult.PASS; }

    default InteractionResult interact(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        ItemInteractionResult with = useItemOn(player.getItemInHand(hand), state, level, pos, player, hand, hit);
        if (with != ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION || hand != InteractionHand.MAIN_HAND) return with.result();
        return useWithoutItem(state, level, pos, player, hit);
    }
}
