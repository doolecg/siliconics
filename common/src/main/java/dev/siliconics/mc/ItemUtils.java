package dev.siliconics.mc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

public final class ItemUtils {
    private ItemUtils() {}
    /** Uses up one of what is held and gives the filled one: into the hand if it was the last, or into the inventory. */
    public static ItemStack createFilledResult(ItemStack held, EntityPlayer player, ItemStack filled) {
        if (player.capabilities.isCreativeMode) {
            if (!Players.contains(player.inventory, s -> Stacks.isSameItemSameComponents(s, filled))) player.inventory.addItemStackToInventory(filled);
            return held;
        }
        held.shrink(1);
        if (held.isEmpty()) return filled;
        if (!player.inventory.addItemStackToInventory(filled)) player.dropItem(filled, false);
        return held;
    }
}
