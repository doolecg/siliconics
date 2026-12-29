package dev.siliconics.mc;

import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.common.crafting.IShapedRecipe;

/** A crafting recipe of the game, with its own class behind it. */
public class GameRecipe implements CraftingRecipe {
    public final IRecipe of;
    GameRecipe(IRecipe of) { this.of = of; }
    static GameRecipe wrap(IRecipe r) { return r instanceof IShapedRecipe s ? new ShapedRecipe(s) : new GameRecipe(r); }
    @Override public boolean matches(CraftingInput in, World level) { return of.matches(in.grid(), level); }
    @Override public ItemStack assemble(CraftingInput in, HolderLookup.Provider registries) { return of.getCraftingResult(in.grid()); }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) { return of.getRecipeOutput(); }
    @Override public boolean canCraftInDimensions(int width, int height) { return of.canFit(width, height); }
    @Override public NonNullList<Ingredient> getIngredients() { return of.getIngredients(); }
    @Override public NonNullList<ItemStack> getRemainingItems(CraftingInput in) {
        NonNullList<ItemStack> all = of.getRemainingItems(in.grid()), out = NonNullList.withSize(in.size(), ItemStack.EMPTY);
        for (int y = 0; y < in.height(); y++) for (int x = 0; x < in.width(); x++) out.set(y * in.width() + x, all.get(y * 3 + x));
        return out;
    }
    @Override public boolean isSpecial() { return of.isDynamic(); }
    @Override public String getGroup() { return of.getGroup(); }
    @Override public RecipeSerializer<?> getSerializer() { throw new UnsupportedOperationException("Recipes of the game are not written"); }
}
