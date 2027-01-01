package dev.siliconics.mc;

import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** What the item that a block was placed from hands to the block entity. */
public record DataComponentInput(ItemStack stack) {
    public <T> @Nullable T get(DataComponentType<T> type) { return stack.get(type); }
    public <T> T getOrDefault(DataComponentType<T> type, T or) { return stack.getOrDefault(type, or); }
}
