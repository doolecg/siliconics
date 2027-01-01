package dev.siliconics.forge.compat;

import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.terminal.Mirror;
import dev.siliconics.forge.ChemicalMod;
import dev.siliconics.forge.ForgePlatform;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.platform.Platform;
import dev.siliconics.terminal.TerminalKind;
import dev.siliconics.terminal.TerminalMenu;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fluids.FluidStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Puts a recipe shown by a recipe viewer into the grid of a crafting terminal, or writes it down in a pattern terminal. JEI and
 * EMI each hand over the slots of the recipe in their own form and get back what was wrong, if anything.
 */
final class Transfer {
    private Transfer() {}

    /** One slot of a recipe as a viewer shows it: the items it would take, a fluid, or a chemical. */
    record Shown(List<ItemStack> items, FluidStack fluid, @Nullable ResAmount chemical) {}

    /** The first chemical among what a viewer shows, or null. */
    static @Nullable ResAmount chemical(Stream<?> ingredients) {
        ChemicalMod mod = ForgePlatform.chemicalMod();
        return mod == null ? null : ingredients.map(mod::shown).filter(Objects::nonNull).findFirst().orElse(null);
    }

    /** Whether a slot holds the circuit of a machine, which is set on it and never used up. */
    static boolean circuit(List<ItemStack> items) { return !items.isEmpty() && Platform.GET.settings().number(items.get(0)) > 0; }

    /** Why a recipe could not be moved, and which inputs are missing, by their place among the inputs. */
    record Refusal(Component why, List<Integer> missing) {}

    static @Nullable Refusal run(TerminalMenu menu, List<Shown> inputs, List<Shown> outputs, Player player, boolean max, boolean doTransfer, boolean crafting) {
        if (menu.kind == TerminalKind.PLAIN) return new Refusal(Text.of("jei.not_crafting"), List.of());
        Keys keys = Keys.in(player.level().registryAccess());
        if (menu.kind == TerminalKind.PATTERN) {
            if (crafting) {
                if (doTransfer) menu.requestGrid(inputs.stream().map(shown -> options(keys, shown)).toList(), false);
                return null;
            }
            List<TerminalMenu.Sample> in = samples(keys, inputs), out = samples(keys, outputs);
            if (!TerminalMenu.fits(player.level().registryAccess(), in, out)) return new Refusal(Text.of("jei.too_large"), List.of());
            if (doTransfer) menu.requestProcessing(in, out);
            return null;
        }
        if (!crafting) return new Refusal(Text.of("jei.use_pattern"), List.of());

        // What the player could draw on: the list of the network and their own inventory.
        Map<ResKey, Long> stock = new HashMap<>();
        for (Mirror.Entry e : menu.mirror.entries()) stock.merge(e.key(), e.count(), Long::sum);
        for (ItemStack s : player.getInventory().items) {
            ResKey key = keys.of(s);
            if (key != null) stock.merge(key, (long) s.getCount(), Long::sum);
        }
        for (int i = 0; i < 9; i++) {
            ItemStack in = menu.getSlot(TerminalMenu.gridSlot(i)).getItem();
            ResKey key = keys.of(in);
            if (key != null) stock.merge(key, (long) in.getCount(), Long::sum);
        }

        List<List<ResKey>> cells = new ArrayList<>();
        List<Integer> missing = new ArrayList<>();
        for (int i = 0; i < inputs.size(); i++) {
            List<ResKey> options = options(keys, inputs.get(i));
            cells.add(options);
            if (options.isEmpty()) continue;
            ResKey found = options.stream().filter(k -> stock.getOrDefault(k, 0L) > 0).findFirst().orElse(null);
            if (found == null) missing.add(i);
            else stock.merge(found, -1L, Long::sum);
        }
        if (!missing.isEmpty()) return new Refusal(Text.of("jei.missing"), missing);
        if (doTransfer) menu.requestGrid(cells, max);
        return null;
    }

    private static List<ResKey> options(Keys keys, Shown shown) {
        return shown.items().stream().map(keys::of).filter(Objects::nonNull).distinct().limit(64).toList();
    }

    /**
     * One sample for each slot that has an item, a fluid or a chemical, with the other items the slot accepts, as a tag allows. Repeats of
     * the same thing are added together.
     */
    private static List<TerminalMenu.Sample> samples(Keys keys, List<Shown> slots) {
        Map<ResKey, TerminalMenu.Sample> out = new java.util.LinkedHashMap<>();
        for (Shown shown : slots) {
            if (shown.chemical() != null) {
                ResAmount c = shown.chemical();
                out.merge(c.key(), new TerminalMenu.Sample(c.key(), c.amount(), List.of()), (a, b) -> new TerminalMenu.Sample(c.key(), a.amount() + b.amount(), List.of()));
                continue;
            }
            FluidStack fluid = shown.fluid();
            ItemStack first = shown.items().isEmpty() ? ItemStack.EMPTY : shown.items().get(0);
            ResKey key = !fluid.isEmpty() ? keys.of(fluid.getFluid(), DataComponentPatch.ofTag(fluid.getTag())) : keys.of(first);
            if (key == null) continue;
            long amount = !fluid.isEmpty() ? fluid.getAmount() : first.getCount();
            List<ResKey> options = fluid.isEmpty() ? options(keys, shown) : List.of();
            // A page may name one circuit twice, and a machine has only the one.
            if (fluid.isEmpty() && circuit(shown.items())) out.putIfAbsent(key, new TerminalMenu.Sample(key, 1, List.of()));
            else out.merge(key, new TerminalMenu.Sample(key, amount, options), (a, b) -> new TerminalMenu.Sample(key, a.amount() + b.amount(), a.options()));
        }
        return List.copyOf(out.values());
    }
}
