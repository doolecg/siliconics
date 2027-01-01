package dev.siliconics.neoforge.compat;

import dev.siliconics.terminal.TerminalMenu;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/** Hands the slots of a recipe in JEI to {@link Transfer}, and turns its answer into JEI's. */
final class JeiTransfer {
    private JeiTransfer() {}

    static @Nullable IRecipeTransferError run(IRecipeTransferHandlerHelper helper, TerminalMenu menu, IRecipeSlotsView slots, Player player,
            boolean max, boolean doTransfer, boolean crafting) {
        List<IRecipeSlotView> inputs = slots.getSlotViews(RecipeIngredientRole.INPUT);
        List<Transfer.Shown> taken = shown(inputs);
        if (!crafting) {
            // A page of GregTech marks its circuit as a thing that is not used up, not as an input.
            taken = new ArrayList<>(taken);
            for (Transfer.Shown shown : shown(slots.getSlotViews(RecipeIngredientRole.CATALYST))) if (Transfer.circuit(shown.items())) taken.add(shown);
        }
        Transfer.Refusal refusal = Transfer.run(menu, taken, shown(slots.getSlotViews(RecipeIngredientRole.OUTPUT)), player, max, doTransfer, crafting);
        if (refusal == null) return null;
        if (refusal.missing().isEmpty()) return helper.createUserErrorWithTooltip(refusal.why());
        return helper.createUserErrorForMissingSlots(refusal.why(), refusal.missing().stream().map(inputs::get).toList());
    }

    private static List<Transfer.Shown> shown(List<IRecipeSlotView> views) {
        return views.stream().map(view -> new Transfer.Shown(view.getItemStacks().toList(),
                view.getIngredients(NeoForgeTypes.FLUID_STACK).findFirst().orElse(FluidStack.EMPTY),
                Transfer.chemical(view.getAllIngredients().map(ITypedIngredient::getIngredient)))).toList();
    }
}
