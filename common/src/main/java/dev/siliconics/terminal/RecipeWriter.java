package dev.siliconics.terminal;

import dev.siliconics.Keys;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Ingredient;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.mc.Kind;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Stacks;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Turns what a terminal shows into the recipe that a stick holds. */
final class RecipeWriter {
    private RecipeWriter() {}

    /** The recipe in the crafting grid, for a fabricator. Null if the grid makes nothing that can be stored. */
    static @Nullable Recipe crafting(WorldServer level, IInventory grid) {
        GridCraft craft = GridCraft.of(level, grid);
        if (craft == null) return null;
        Keys keys = Keys.in(Levels.registryAccess(level));
        ResKey result = keys.of(craft.result());
        if (result == null) return null;
        List<net.minecraft.item.crafting.Ingredient> accepted = craft.recipe().value().getIngredients();
        Map<List<ResKey>, Long> inputs = new LinkedHashMap<>();
        for (int i = 0; i < TerminalAccess.GRID; i++) {
            ItemStack stack = grid.getStackInSlot(i);
            if (stack.isEmpty()) continue;
            ResKey exact = keys.of(stack);
            if (exact == null) return null;
            inputs.merge(options(keys, accepted, stack, exact), 1L, Long::sum);
        }
        Map<ResKey, Long> extras = new LinkedHashMap<>();
        for (ItemStack left : craft.remainders()) {
            ResKey key = keys.of(left);
            if (key != null) extras.merge(key, (long) left.getCount(), Long::sum);
        }
        String id = craft.recipe().id().toString();
        // A special recipe makes a different thing from different items, so its sticks must not share a name.
        if (craft.recipe().value().isSpecial()) id += "/" + Integer.toHexString(31 * inputs.hashCode() + result.hashCode());
        return new Recipe(id, new ResAmount(result, craft.result().getCount()), ingredients(inputs), amounts(extras), "", true);
    }

    /** The item in the grid first, then whatever else the recipe takes in its place. */
    private static List<ResKey> options(Keys keys, List<net.minecraft.item.crafting.Ingredient> accepted, ItemStack stack, ResKey exact) {
        net.minecraft.item.crafting.Ingredient narrowest = null;
        for (var ingredient : accepted) {
            if (ingredient.apply(stack) && (narrowest == null || ingredient.getMatchingStacks().length < narrowest.getMatchingStacks().length)) narrowest = ingredient;
        }
        LinkedHashSet<ResKey> out = new LinkedHashSet<>();
        out.add(exact);
        if (narrowest != null) {
            for (ItemStack option : narrowest.getMatchingStacks()) {
                ResKey key = keys.of(Kind.of(option).stack(1));
                if (key != null) out.add(key);
            }
        }
        return List.copyOf(out);
    }

    /** A recipe for a machine, set by hand. The first output is the result. Null without a maker, an input and an output. */
    static @Nullable Recipe processing(WorldServer level, List<ItemStack> in, List<ItemStack> out, String maker) {
        Keys keys = Keys.in(Levels.registryAccess(level));
        Map<List<ResKey>, Long> inputs = new LinkedHashMap<>();
        Map<ResKey, Long> kept = new LinkedHashMap<>();
        for (ItemStack stack : in) {
            ResKey key = key(keys, stack);
            if (key == null) continue;
            Ghost ghost = Ghost.of(stack);
            LinkedHashSet<ResKey> options = new LinkedHashSet<>(List.of(key));
            for (String other : ghost.options()) options.add(ResKey.item(other));
            inputs.merge(List.copyOf(options), amount(stack), Long::sum);
            // Given back after each run, so the planner needs only one, however often the recipe runs.
            if (ghost.kept()) kept.merge(key, amount(stack), Long::sum);
        }
        Map<ResKey, Long> outputs = new LinkedHashMap<>();
        for (ItemStack stack : out) {
            ResKey key = key(keys, stack);
            if (key != null) outputs.merge(key, amount(stack), Long::sum);
        }
        if (maker.isBlank() || inputs.isEmpty() || outputs.isEmpty()) return null;
        List<ResAmount> made = amounts(outputs);
        List<ResAmount> extras = new ArrayList<>(made.subList(1, made.size()));
        extras.addAll(amounts(kept));
        String id = "processing/" + Integer.toHexString(31 * (31 * inputs.hashCode() + outputs.hashCode()) + kept.hashCode());
        return new Recipe(id, made.getFirst(), ingredients(inputs), extras, maker.strip(), false);
    }

    /** The item of a sample, or the fluid or chemical it stands for. */
    static @Nullable ResKey key(Keys keys, ItemStack stack) {
        Ghost ghost = Ghost.of(stack);
        return ghost.isFluid() ? ghost.chemical() ? ResKey.gas(ghost.fluid()) : ResKey.fluid(ghost.fluid()) : keys.of(withoutMark(stack));
    }
    private static long amount(ItemStack stack) {
        Ghost ghost = Ghost.of(stack);
        return ghost.isFluid() ? ghost.mb() : stack.getCount();
    }
    /** The mark says how to read a sample and is no part of the item. */
    private static ItemStack withoutMark(ItemStack stack) {
        if (!Stacks.has(stack, Ghost.TYPE.get())) return stack;
        ItemStack plain = stack.copy();
        Stacks.remove(plain, Ghost.TYPE.get());
        return plain;
    }

    private static List<Ingredient> ingredients(Map<List<ResKey>, Long> from) {
        return from.entrySet().stream().map(e -> new Ingredient(e.getKey(), e.getValue())).toList();
    }
    private static List<ResAmount> amounts(Map<ResKey, Long> from) {
        return from.entrySet().stream().map(e -> new ResAmount(e.getKey(), e.getValue())).toList();
    }
}
