package dev.siliconics.guide;

import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.making.LithographyRecipe;
import dev.siliconics.making.Making;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Stacks;
import dev.siliconics.nas.NasFeature;
import dev.siliconics.nas.RecoveryRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;

/** How the book draws the recipe types of this mod. */
public final class GuideCards {
    private GuideCards() {}

    public static void register() {
        GuideRecipes.register(Siliconics.id("lithography"), recipe -> lithography((LithographyRecipe) recipe));
        GuideRecipes.register(Siliconics.id("recovery"), recipe -> recovery((RecoveryRecipe) recipe));
    }

    private static List<ItemStack> stacks(Ingredient ingredient, int count) { return java.util.Arrays.stream(ingredient.getMatchingStacks()).map(s -> Stacks.copyWithCount(s, count)).toList(); }
    private static Component seconds(int ticks) { return Component.translatable("siliconics.guide.seconds", Text.number(ticks / 20.0)); }

    private static GuideRecipes.Card lithography(LithographyRecipe r) {
        List<List<ItemStack>> inputs = new ArrayList<>();
        inputs.add(stacks(r.input().ingredient(), r.input().count()));
        r.second().ifPresent(p -> inputs.add(stacks(p.ingredient(), p.count())));
        inputs.add(List.of(Stacks.of(r.mask())));
        List<Component> notes = new ArrayList<>(List.of(seconds(r.ticks()), Text.of("guide.energy", Text.count(r.energy()))));
        if (r.clean()) notes.add(Text.of("guide.clean"));
        return new GuideRecipes.Card(Siliconics.id("lithography"), Stacks.of(Making.LITHOGRAPHY.block().get()), inputs.size(), inputs, r.result().copy(), notes);
    }

    private static GuideRecipes.Card recovery(RecoveryRecipe r) {
        List<List<ItemStack>> inputs = new ArrayList<>();
        List<ItemStack> broken = stacks(r.input(), 1);
        inputs.add(broken);
        for (RecoveryRecipe.Material m : r.materials()) inputs.add(stacks(m.item(), m.count()));
        List<Component> notes = new ArrayList<>(List.of(seconds(r.ticks())));
        // Which of several results comes out is chance, so the others are named.
        for (int i = 1; i < r.results().size(); i++) notes.add(Text.of("guide.or", Stacks.getHoverName(Stacks.of(r.results().get(i).item()))));
        ItemStack made = r.repairs() ? broken.isEmpty() ? ItemStack.EMPTY : broken.getFirst() : Stacks.of(r.results().getFirst().item());
        return new GuideRecipes.Card(Siliconics.id("recovery"), Stacks.of(NasFeature.BENCH.block().get()), Math.min(3, inputs.size()), inputs, made, notes);
    }
}
