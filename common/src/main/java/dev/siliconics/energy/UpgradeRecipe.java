package dev.siliconics.energy;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.TransmuteRecipe;
import net.minecraft.world.item.crafting.TransmuteResult;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;

/**
 * Makes one item into a better one that keeps what the first carried, such as its charge. The game has a recipe for that, but it
 * shows a single material however many are needed.
 */
final class UpgradeRecipe extends TransmuteRecipe {
    private static final MapCodec<UpgradeRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Recipe.CommonInfo.MAP_CODEC.forGetter(r -> r.commonInfo), CraftingRecipe.CraftingBookInfo.MAP_CODEC.forGetter(r -> r.bookInfo),
            Ingredient.CODEC.fieldOf("input").forGetter(r -> r.input), Ingredient.CODEC.fieldOf("material").forGetter(r -> r.material),
            Codec.intRange(1, 8).optionalFieldOf("material_count", 1).forGetter(r -> r.count),
            TransmuteResult.CODEC.fieldOf("result").forGetter(r -> r.result)).apply(i, UpgradeRecipe::new));

    private final Ingredient input, material;
    private final int count;
    private final TransmuteResult result;

    private UpgradeRecipe(Recipe.CommonInfo common, CraftingRecipe.CraftingBookInfo book, Ingredient input, Ingredient material, int count, TransmuteResult result) {
        super(common, book, input, material, MinMaxBounds.Ints.exactly(count), result, false);
        this.input = input;
        this.material = material;
        this.count = count;
        this.result = result;
    }

    /** Typed as the game's own recipe, because {@link #getSerializer} has to be. */
    static RecipeSerializer<TransmuteRecipe> serializer() {
        MapCodec<TransmuteRecipe> codec = CODEC.xmap(r -> r, r -> (UpgradeRecipe) r);
        return new RecipeSerializer<>(codec, ByteBufCodecs.fromCodecWithRegistries(codec.codec()));
    }
    @Override public RecipeSerializer<TransmuteRecipe> getSerializer() { return Energy.UPGRADE.get(); }

    @Override public List<RecipeDisplay> display() {
        List<SlotDisplay> slots = new ArrayList<>(List.of(input.display()));
        slots.addAll(Collections.nCopies(count, material.display()));
        RecipeDisplay own = super.display().getFirst();
        return List.of(new ShapelessCraftingRecipeDisplay(slots, own.result(), own.craftingStation()));
    }
}
