package dev.siliconics.forge.compat;

import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.Terminals;
import java.util.Optional;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.RecipeType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.CraftingRecipe;

/** Crafting recipes: into the grid, or into the samples of a pattern terminal. */
record CraftingTransfer(IRecipeTransferHandlerHelper helper) implements IRecipeTransferHandler<TerminalMenu, CraftingRecipe> {
    @Override public Class<? extends TerminalMenu> getContainerClass() { return TerminalMenu.class; }
    @Override public Optional<MenuType<TerminalMenu>> getMenuType() { return Optional.of(Terminals.MENU.get()); }
    @Override public RecipeType<CraftingRecipe> getRecipeType() { return RecipeTypes.CRAFTING; }

    @Override public IRecipeTransferError transferRecipe(TerminalMenu menu, CraftingRecipe recipe, IRecipeSlotsView slots, Player player, boolean max, boolean doTransfer) {
        return JeiTransfer.run(helper, menu, slots, player, max, doTransfer, true);
    }
}
