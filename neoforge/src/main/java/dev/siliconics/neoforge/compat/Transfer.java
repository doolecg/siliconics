package dev.siliconics.neoforge.compat;

import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.terminal.Mirror;
import dev.siliconics.terminal.TerminalKind;
import dev.siliconics.terminal.TerminalMenu;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.neoforge.NeoForgeTypes;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Puts a recipe shown by JEI into the grid of a crafting terminal, or writes it down in a pattern terminal. */
final class Transfer {
    private Transfer() {}

    static @Nullable IRecipeTransferError run(IRecipeTransferHandlerHelper helper, TerminalMenu menu, IRecipeSlotsView slots, Player player,
            boolean max, boolean doTransfer, boolean crafting) {
        if (menu.kind == TerminalKind.PLAIN) return helper.createUserErrorWithTooltip(Text.of("jei.not_crafting"));
        Keys keys = Keys.in(player.registryAccess());
        if (menu.kind == TerminalKind.PATTERN) {
            if (crafting) {
                if (doTransfer) menu.requestGrid(slots.getSlotViews(RecipeIngredientRole.INPUT).stream().map(view -> options(keys, view)).toList(), false);
                return null;
            }
            List<TerminalMenu.Sample> in = samples(keys, slots.getSlotViews(RecipeIngredientRole.INPUT)), out = samples(keys, slots.getSlotViews(RecipeIngredientRole.OUTPUT));
            if (!TerminalMenu.fits(player.registryAccess(), in, out)) return helper.createUserErrorWithTooltip(Text.of("jei.too_large"));
            if (doTransfer) menu.requestProcessing(in, out);
            return null;
        }
        if (!crafting) return helper.createUserErrorWithTooltip(Text.of("jei.use_pattern"));

        // What the player could draw on: the list of the network and their own inventory.
        Map<ResKey, Long> stock = new HashMap<>();
        for (Mirror.Entry e : menu.mirror.entries()) stock.merge(e.key(), e.count(), Long::sum);
        for (ItemStack s : player.getInventory().getNonEquipmentItems()) {
            ResKey key = keys.of(s);
            if (key != null) stock.merge(key, (long) s.getCount(), Long::sum);
        }
        for (int i = 0; i < 9; i++) {
            ItemStack in = menu.getSlot(TerminalMenu.gridSlot(i)).getItem();
            ResKey key = keys.of(in);
            if (key != null) stock.merge(key, (long) in.getCount(), Long::sum);
        }

        List<List<ResKey>> cells = new ArrayList<>();
        List<IRecipeSlotView> missing = new ArrayList<>();
        for (IRecipeSlotView view : slots.getSlotViews(RecipeIngredientRole.INPUT)) {
            List<ResKey> options = options(keys, view);
            cells.add(options);
            if (options.isEmpty()) continue;
            ResKey found = options.stream().filter(k -> stock.getOrDefault(k, 0L) > 0).findFirst().orElse(null);
            if (found == null) missing.add(view);
            else stock.merge(found, -1L, Long::sum);
        }
        if (!missing.isEmpty()) return helper.createUserErrorForMissingSlots(Text.of("jei.missing"), missing);
        if (doTransfer) menu.requestGrid(cells, max);
        return null;
    }

    private static List<ResKey> options(Keys keys, IRecipeSlotView view) {
        return view.getItemStacks().map(keys::of).filter(Objects::nonNull).distinct().limit(64).toList();
    }

    /**
     * One sample for each slot that has an item or a fluid, with the other items the slot accepts, as a tag allows. Repeats of
     * the same thing are added together.
     */
    private static List<TerminalMenu.Sample> samples(Keys keys, List<IRecipeSlotView> views) {
        Map<ResKey, TerminalMenu.Sample> out = new java.util.LinkedHashMap<>();
        for (IRecipeSlotView view : views) {
            FluidStack fluid = view.getIngredients(NeoForgeTypes.FLUID_STACK).findFirst().orElse(FluidStack.EMPTY);
            ItemStack first = view.getItemStacks().findFirst().orElse(ItemStack.EMPTY);
            ResKey key = !fluid.isEmpty() ? keys.of(fluid.getFluid(), fluid.getComponentsPatch()) : keys.of(first);
            if (key == null) continue;
            long amount = !fluid.isEmpty() ? fluid.getAmount() : first.getCount();
            List<ResKey> options = fluid.isEmpty() ? options(keys, view) : List.of();
            out.merge(key, new TerminalMenu.Sample(key, amount, options), (a, b) -> new TerminalMenu.Sample(key, a.amount() + b.amount(), a.options()));
        }
        return List.copyOf(out.values());
    }
}
