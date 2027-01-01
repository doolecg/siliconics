package dev.siliconics.mc;

import net.minecraft.world.item.ItemStack;

public record SingleRecipeInput(ItemStack item) implements RecipeInput {
    @Override public ItemStack getItem(int index) { return item; }
    @Override public int size() { return 1; }
}
