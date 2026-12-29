package dev.siliconics.mc;

import net.minecraft.item.ItemStack;

public interface RecipeInput {
    ItemStack getItem(int slot);
    int size();
    default boolean isEmpty() { for (int i = 0; i < size(); i++) if (!getItem(i).isEmpty()) return false; return true; }
}
