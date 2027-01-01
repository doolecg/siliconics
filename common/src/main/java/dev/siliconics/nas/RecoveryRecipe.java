package dev.siliconics.nas;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

/**
 * What the recovery bench does with one kind of item. Without results it repairs the drive put in. With results the
 * input becomes one of them, picked by weight.
 *
 * @param ticks time the work takes
 */
public record RecoveryRecipe(Ingredient input, List<Material> materials, List<Result> results, int ticks) implements Recipe<SingleRecipeInput> {
    public record Material(Ingredient item, int count) {
        static final Codec<Material> CODEC = RecordCodecBuilder.create(i -> i.group(
                Ingredient.CODEC.fieldOf("item").forGetter(Material::item), Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Material::count)).apply(i, Material::new));
    }
    public record Result(Item item, int weight) {
        static final Codec<Result> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Result::item), Codec.intRange(1, 1_000_000).optionalFieldOf("weight", 1).forGetter(Result::weight)).apply(i, Result::new));
    }

    private static final Codec<List<Material>> MATERIAL_LIST = Material.CODEC.listOf().validate(l -> l.size() <= RecoveryBenchEntity.MATERIALS
            ? DataResult.success(l) : DataResult.error(() -> "A recovery recipe takes at most " + RecoveryBenchEntity.MATERIALS + " materials"));
    private static final MapCodec<RecoveryRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Ingredient.CODEC.fieldOf("input").forGetter(RecoveryRecipe::input), MATERIAL_LIST.fieldOf("materials").forGetter(RecoveryRecipe::materials),
            Result.CODEC.listOf().optionalFieldOf("results", List.of()).forGetter(RecoveryRecipe::results),
            Codec.intRange(1, 1_000_000).optionalFieldOf("ticks", 200).forGetter(RecoveryRecipe::ticks)).apply(i, RecoveryRecipe::new));

    static RecipeSerializer<RecoveryRecipe> serializer() { return new RecipeSerializer<>(CODEC, ByteBufCodecs.fromCodecWithRegistries(CODEC.codec())); }

    /** The recipes the server sent, which is all a client knows of them. */
    private static volatile Collection<RecipeHolder<RecoveryRecipe>> received = List.of();
    public static void received(RecipeMap map) { received(map.byType(NasFeature.RECOVERY.get())); }
    public static void received(Collection<RecipeHolder<RecoveryRecipe>> all) { received = all; }
    public static Collection<RecipeHolder<RecoveryRecipe>> received() { return received; }

    public boolean repairs() { return results.isEmpty(); }

    public ItemStack pick(RandomSource random) {
        int roll = random.nextInt(results.stream().mapToInt(Result::weight).sum());
        for (Result r : results) if ((roll -= r.weight()) < 0) return new ItemStack(r.item());
        throw new IllegalStateException("No result was picked");
    }

    @Override public boolean matches(SingleRecipeInput in, Level level) { return input.test(in.item()); }
    @Override public ItemStack assemble(SingleRecipeInput in) { return repairs() ? in.item().copy() : new ItemStack(results.getFirst().item()); }
    @Override public boolean isSpecial() { return true; }
    @Override public boolean showNotification() { return false; }
    @Override public String group() { return ""; }
    @Override public RecipeSerializer<RecoveryRecipe> getSerializer() { return NasFeature.RECOVERY_SERIALIZER.get(); }
    @Override public RecipeType<RecoveryRecipe> getType() { return NasFeature.RECOVERY.get(); }
    @Override public PlacementInfo placementInfo() { return PlacementInfo.NOT_PLACEABLE; }
    @Override public RecipeBookCategory recipeBookCategory() { return RecipeBookCategories.CRAFTING_MISC; }
}
