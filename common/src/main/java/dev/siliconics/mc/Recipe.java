package dev.siliconics.mc;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;

public interface Recipe<I extends RecipeInput> {
    boolean matches(I in, World level);
    ItemStack assemble(I in, HolderLookup.Provider registries);
    ItemStack getResultItem(HolderLookup.Provider registries);
    boolean canCraftInDimensions(int width, int height);
    RecipeSerializer<?> getSerializer();
    RecipeType<?> getType();
    default NonNullList<Ingredient> getIngredients() { return NonNullList.create(); }
    default NonNullList<ItemStack> getRemainingItems(I in) {
        NonNullList<ItemStack> out = NonNullList.withSize(in.size(), ItemStack.EMPTY);
        for (int i = 0; i < out.size(); i++) out.set(i, net.minecraftforge.common.ForgeHooks.getContainerItem(in.getItem(i)));
        return out;
    }
    default boolean isSpecial() { return false; }
    default boolean showNotification() { return true; }
    default String getGroup() { return ""; }
    default ItemStack getToastSymbol() { return ItemStack.EMPTY; }
}
