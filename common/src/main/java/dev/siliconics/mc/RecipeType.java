package dev.siliconics.mc;

public interface RecipeType<T extends Recipe<?>> {
    RecipeType<CraftingRecipe> CRAFTING = new RecipeType<>() { @Override public String toString() { return "crafting"; } };
}
