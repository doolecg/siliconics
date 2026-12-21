package dev.siliconics.neoforge.compat;

import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.Terminals;
import java.util.Optional;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.recipe.transfer.IUniversalRecipeTransferHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;

/** Every other kind of recipe can only be written down as a processing recipe. */
record ProcessingTransfer(IRecipeTransferHandlerHelper helper) implements IUniversalRecipeTransferHandler<TerminalMenu> {
    @Override public Class<? extends TerminalMenu> getContainerClass() { return TerminalMenu.class; }
    @Override public Optional<MenuType<TerminalMenu>> getMenuType() { return Optional.of(Terminals.MENU.get()); }

    @Override public IRecipeTransferError transferRecipe(TerminalMenu menu, Object recipe, IRecipeSlotsView slots, Player player, boolean max, boolean doTransfer) {
        return JeiTransfer.run(helper, menu, slots, player, max, doTransfer, false);
    }
}
