package dev.siliconics.energy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.mc.SimpleRecipeSerializer;
import java.util.Collections;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.siliconics.mc.ByteBufCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** Makes one item into a better one that keeps what the first carried, such as its charge. */
record UpgradeRecipe(CraftingBookCategory category, Ingredient input, Ingredient material, int count, Item result) implements CraftingRecipe, dev.siliconics.mc.OwnRecipe<CraftingContainer> {
    private static final MapCodec<UpgradeRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            CraftingBookCategory.CODEC.optionalFieldOf("category", CraftingBookCategory.MISC).forGetter(UpgradeRecipe::category),
            dev.siliconics.mc.GameCodecs.INGREDIENT.fieldOf("input").forGetter(UpgradeRecipe::input), dev.siliconics.mc.GameCodecs.INGREDIENT.fieldOf("material").forGetter(UpgradeRecipe::material),
            Codec.intRange(1, 8).optionalFieldOf("material_count", 1).forGetter(UpgradeRecipe::count),
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("result").forGetter(UpgradeRecipe::result)).apply(i, UpgradeRecipe::new));

    static RecipeSerializer<UpgradeRecipe> serializer() { return new SimpleRecipeSerializer<>(CODEC, ByteBufCodecs.fromCodecWithRegistries(CODEC.codec())); }
    @Override public RecipeSerializer<?> getSerializer() { return Energy.UPGRADE.get(); }

    @Override public boolean matches(CraftingContainer grid, Level level) {
        int from = 0, with = 0;
        for (ItemStack s : grid.getItems()) {
            if (s.isEmpty()) continue;
            if (input.test(s)) from++;
            else if (material.test(s)) with++;
            else return false;
        }
        return from == 1 && with == count;
    }
    @Override public ItemStack assemble(CraftingContainer grid, RegistryAccess registries) {
        for (ItemStack s : grid.getItems()) if (!s.isEmpty() && input.test(s)) return s.transmuteCopy(result, 1);
        return ItemStack.EMPTY;
    }
    @Override public boolean canCraftInDimensions(int width, int height) { return width * height > count; }
    @Override public ItemStack getResultItem(RegistryAccess registries) { return new ItemStack(result); }
    @Override public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> all = NonNullList.create();
        all.add(input);
        all.addAll(Collections.nCopies(count, material));
        return all;
    }
}
