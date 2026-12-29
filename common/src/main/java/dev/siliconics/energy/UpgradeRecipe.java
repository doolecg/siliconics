package dev.siliconics.energy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.ByteBufCodecs;
import dev.siliconics.mc.CraftingBookCategory;
import dev.siliconics.mc.CraftingInput;
import dev.siliconics.mc.CraftingRecipe;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.HolderLookup;
import dev.siliconics.mc.RecipeSerializer;
import dev.siliconics.mc.SimpleRecipeSerializer;
import dev.siliconics.mc.Stacks;
import java.util.Collections;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.util.NonNullList;
import net.minecraft.world.World;

/** Makes one item into a better one that keeps what the first carried, such as its charge. */
record UpgradeRecipe(CraftingBookCategory category, Ingredient input, Ingredient material, int count, Item result) implements CraftingRecipe {
    private static final MapCodec<UpgradeRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            CraftingBookCategory.CODEC.optionalFieldOf("category", CraftingBookCategory.MISC).forGetter(UpgradeRecipe::category),
            GameCodecs.INGREDIENT.fieldOf("input").forGetter(UpgradeRecipe::input), GameCodecs.INGREDIENT.fieldOf("material").forGetter(UpgradeRecipe::material),
            Codec.intRange(1, 8).optionalFieldOf("material_count", 1).forGetter(UpgradeRecipe::count),
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("result").forGetter(UpgradeRecipe::result)).apply(i, UpgradeRecipe::new));

    static RecipeSerializer<UpgradeRecipe> serializer() { return new SimpleRecipeSerializer<>(CODEC, ByteBufCodecs.fromCodecWithRegistries(CODEC.codec())); }
    @Override public RecipeSerializer<?> getSerializer() { return Energy.UPGRADE.get(); }

    @Override public boolean matches(CraftingInput grid, World level) {
        int from = 0, with = 0;
        for (ItemStack s : grid.items()) {
            if (s.isEmpty()) continue;
            if (input.apply(s)) from++;
            else if (material.apply(s)) with++;
            else return false;
        }
        return from == 1 && with == count;
    }
    @Override public ItemStack assemble(CraftingInput grid, HolderLookup.Provider registries) {
        for (ItemStack s : grid.items()) if (!s.isEmpty() && input.apply(s)) return Stacks.transmuteCopy(s, result, 1);
        return ItemStack.EMPTY;
    }
    @Override public boolean canCraftInDimensions(int width, int height) { return width * height > count; }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) { return Stacks.of(result); }
    @Override public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> all = NonNullList.create();
        all.add(input);
        all.addAll(Collections.nCopies(count, material));
        return all;
    }
}
