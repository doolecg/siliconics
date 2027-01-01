package dev.siliconics.platform;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

/** For an item that acts on a block before the block does. Another loader can have its own version of this file. */
public interface UsedFirst {
    /** NeoForge calls this by its name. Runs on both sides. Return PASS to let the block react. */
    InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context);
}
