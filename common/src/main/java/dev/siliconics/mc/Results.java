package dev.siliconics.mc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;

/** The answer to a use in the air, with whatever is in the hand now. */
public final class Results {
    private Results() {}
    public static InteractionResultHolder<ItemStack> held(EnumActionResult result, EntityPlayer player, EnumHand hand) { return new InteractionResultHolder<>(result, player.getHeldItem(hand)); }
}
