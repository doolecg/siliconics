package dev.siliconics.nas;

import dev.siliconics.mc.SimpleRecipeSerializer;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import dev.siliconics.mc.ByteBufCodecs;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import dev.siliconics.mc.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import dev.siliconics.mc.SingleRecipeInput;
import net.minecraft.world.level.Level;

/**
 * What the recovery bench does with one kind of item. Without results it repairs the drive put in. With results the
 * input becomes one of them, picked by weight.
 *
 * @param ticks time the work takes
 */
public record RecoveryRecipe(Ingredient input, List<Material> materials, List<Result> results, int ticks) implements dev.siliconics.mc.OwnRecipe<SingleRecipeInput> {
    public record Material(Ingredient item, int count) {
        static final Codec<Material> CODEC = RecordCodecBuilder.create(i -> i.group(
                dev.siliconics.mc.GameCodecs.INGREDIENT.fieldOf("item").forGetter(Material::item), Codec.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Material::count)).apply(i, Material::new));
    }
    public record Result(Item item, int weight) {
        static final Codec<Result> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(Result::item), Codec.intRange(1, 1_000_000).optionalFieldOf("weight", 1).forGetter(Result::weight)).apply(i, Result::new));
    }

    private static final Codec<List<Material>> MATERIAL_LIST = net.minecraft.util.ExtraCodecs.validate(Material.CODEC.listOf(), l -> l.size() <= RecoveryBenchEntity.MATERIALS
            ? DataResult.success(l) : DataResult.error(() -> "A recovery recipe takes at most " + RecoveryBenchEntity.MATERIALS + " materials"));
    private static final MapCodec<RecoveryRecipe> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            dev.siliconics.mc.GameCodecs.INGREDIENT.fieldOf("input").forGetter(RecoveryRecipe::input), MATERIAL_LIST.fieldOf("materials").forGetter(RecoveryRecipe::materials),
            Result.CODEC.listOf().optionalFieldOf("results", List.of()).forGetter(RecoveryRecipe::results),
            Codec.intRange(1, 1_000_000).optionalFieldOf("ticks", 200).forGetter(RecoveryRecipe::ticks)).apply(i, RecoveryRecipe::new));

    static RecipeSerializer<RecoveryRecipe> serializer() { return new SimpleRecipeSerializer<>(CODEC, ByteBufCodecs.fromCodecWithRegistries(CODEC.codec())); }

    /** Every recovery recipe known on this side. On 1.21.1 the client is sent every recipe. */
    public static Collection<RecipeHolder<RecoveryRecipe>> all(Level level) { return level.getRecipeManager().getAllRecipesFor(NasFeature.RECOVERY.get()).stream().map(RecipeHolder::of).toList(); }

    public boolean repairs() { return results.isEmpty(); }

    public ItemStack pick(RandomSource random) {
        int roll = random.nextInt(results.stream().mapToInt(Result::weight).sum());
        for (Result r : results) if ((roll -= r.weight()) < 0) return new ItemStack(r.item());
        throw new IllegalStateException("No result was picked");
    }

    @Override public boolean matches(SingleRecipeInput in, Level level) { return input.test(in.item()); }
    @Override public ItemStack getResultItem(net.minecraft.core.RegistryAccess registries) { return repairs() ? ItemStack.EMPTY : new ItemStack(results.get(0).item()); }
    @Override public ItemStack assemble(SingleRecipeInput in, net.minecraft.core.RegistryAccess registries) { return repairs() ? in.item().copy() : new ItemStack(results.get(0).item()); }
    @Override public boolean isSpecial() { return true; }
    @Override public boolean showNotification() { return false; }
    @Override public String getGroup() { return ""; }
    @Override public RecipeSerializer<RecoveryRecipe> getSerializer() { return NasFeature.RECOVERY_SERIALIZER.get(); }
    @Override public RecipeType<RecoveryRecipe> getType() { return NasFeature.RECOVERY.get(); }
    @Override public boolean canCraftInDimensions(int width, int height) { return true; }
}
