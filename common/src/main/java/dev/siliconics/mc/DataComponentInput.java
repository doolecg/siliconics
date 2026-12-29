package dev.siliconics.mc;

import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** What a block entity gets from the item it was placed with. */
public record DataComponentInput(ItemStack stack) {
    public <T> @Nullable T get(DataComponentType<T> type) { return Stacks.get(stack, type); }
    public <T> T getOrDefault(DataComponentType<T> type, T or) { return Stacks.getOrDefault(stack, type, or); }
}
