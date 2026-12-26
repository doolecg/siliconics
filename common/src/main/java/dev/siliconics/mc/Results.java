package dev.siliconics.mc;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Newer lines answer every use with one result type; 1.21.1 wraps the held stack in a holder when an item is used in the air. */
public final class Results {
    private Results() {}

    /** The answer to {@code Item#use}, with whatever is in the hand now. */
    public static InteractionResultHolder<ItemStack> held(InteractionResult result, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        return switch (result) {
            case SUCCESS, SUCCESS_NO_ITEM_USED -> InteractionResultHolder.success(stack);
            case CONSUME, CONSUME_PARTIAL -> InteractionResultHolder.consume(stack);
            case FAIL -> InteractionResultHolder.fail(stack);
            case PASS -> InteractionResultHolder.pass(stack);
        };
    }
}
