package dev.siliconics.platform;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

/** For an item that acts on a block before the block does. Stands in for the file of this name in the shared code, which knows nothing of Voxelyn. */
public interface UsedFirst extends net.voxelyn.api.item.UsedFirst {
    /** Runs on both sides. Return PASS to let the block react. */
    InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context);

    @Override default InteractionResult useFirst(ItemStack stack, UseOnContext context) { return onItemUseFirst(stack, context); }
}
