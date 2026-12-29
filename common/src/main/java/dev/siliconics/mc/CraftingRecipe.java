package dev.siliconics.mc;

public interface CraftingRecipe extends Recipe<CraftingInput> {
    @Override default RecipeType<?> getType() { return RecipeType.CRAFTING; }
    default CraftingBookCategory category() { return CraftingBookCategory.MISC; }
}
