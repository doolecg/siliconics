package dev.siliconics.mc;

import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;
import net.minecraftforge.registries.IForgeRegistryEntry;

/** A crafting recipe of the mod, as the game wants it. */
public final class OwnRecipe extends IForgeRegistryEntry.Impl<IRecipe> implements IRecipe {
    public final CraftingRecipe of;
    public OwnRecipe(CraftingRecipe of) { this.of = of; }
    @Override public boolean matches(InventoryCrafting grid, World level) { return of.matches(CraftingInput.of(grid), level); }
    @Override public ItemStack getCraftingResult(InventoryCrafting grid) { return of.assemble(CraftingInput.of(grid), RegistryAccess.GAME); }
    @Override public boolean canFit(int width, int height) { return of.canCraftInDimensions(width, height); }
    @Override public ItemStack getRecipeOutput() { return of.getResultItem(RegistryAccess.GAME); }
    @Override public NonNullList<Ingredient> getIngredients() { return of.getIngredients(); }
    @Override public boolean isDynamic() { return of.isSpecial(); }
    @Override public String getGroup() { return of.getGroup(); }
}
