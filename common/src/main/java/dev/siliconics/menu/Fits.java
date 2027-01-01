package dev.siliconics.menu;

import dev.siliconics.Reg;
import dev.siliconics.computer.Part;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** The things that fit in an empty slot, as its tooltip shows them. */
public record Fits(List<ItemStack> items) implements TooltipComponent {
    /** Everything that could fit in a slot of ours: what the mod adds, and the items of other mods and datapacks that are computer parts. */
    public static List<ItemStack> candidates(HolderLookup.Provider registries) {
        List<ItemStack> out = new ArrayList<>();
        Reg.fillTab(out::add);
        registries.lookup(Part.REGISTRY).ifPresent(parts -> parts.listElementIds().forEach(part ->
                BuiltInRegistries.ITEM.getOptional(part.identifier()).ifPresent(item -> out.add(new ItemStack(item)))));
        return out;
    }

    /** Asks the slot itself, so the answer is never behind its rules. Each item comes once. */
    public static Fits of(Slot slot, List<ItemStack> candidates) {
        Set<Item> seen = new HashSet<>();
        return new Fits(candidates.stream().filter(s -> !s.isEmpty() && slot.mayPlace(s) && seen.add(s.getItem())).toList());
    }
}
