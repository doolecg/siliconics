package dev.siliconics.mc;

import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** What a block entity hands to the item that is dropped for it. */
public final class DataComponentMap {
    private DataComponentMap() {}
    public static final class Builder {
        final ItemStack stack;
        Builder(ItemStack stack) { this.stack = stack; }
        public <T> Builder set(DataComponentType<T> type, @Nullable T value) { Stacks.set(stack, type, value); return this; }
    }
}
