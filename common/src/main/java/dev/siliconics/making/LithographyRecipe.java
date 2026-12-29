package dev.siliconics.making;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.mc.ByteBufCodecs;
import dev.siliconics.mc.ExtraCodecs;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Holder;
import dev.siliconics.mc.HolderLookup;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Recipe;
import dev.siliconics.mc.RecipeHolder;
import dev.siliconics.mc.RecipeInput;
import dev.siliconics.mc.RecipeSerializer;
import dev.siliconics.mc.RecipeType;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.StreamCodec;
import dev.siliconics.mc.StreamCodecs;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.world.World;

/**
 * One job of the lithography machine, read from a data file.
 *
 * @param second a material used up beside the wafer. Without one the material slot must be empty.
 * @param mask   chooses the job and is not used up
 * @param energy FE for the whole job
 * @param ticks  how long the job takes with enough power
 * @param clean  whether the machine has to stand in a clean room
 */
public record LithographyRecipe(Portion input, Optional<Portion> second, Holder<Item> mask, int energy, int ticks, boolean clean, ItemStack result)
        implements Recipe<LithographyRecipe.Input> {

    public record Portion(Ingredient ingredient, int count) {
        static final Codec<Portion> CODEC = RecordCodecBuilder.create(i -> i.group(
                GameCodecs.INGREDIENT.fieldOf("item").forGetter(Portion::ingredient),
                ExtraCodecs.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Portion::count)).apply(i, Portion::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Portion> STREAM_CODEC = StreamCodec.composite(
                GameCodecs.INGREDIENT_STREAM, Portion::ingredient, ByteBufCodecs.VAR_INT, Portion::count, Portion::new);

        /** A drive that still holds something would lose it, so only an empty one will do. */
        boolean takes(ItemStack stack) { return ingredient.apply(stack) && DriveItem.empty(stack); }
        boolean isIn(ItemStack stack) { return takes(stack) && stack.getCount() >= count; }
    }

    /** What lies in the machine. */
    public record Input(ItemStack wafer, ItemStack extra, ItemStack mask) implements RecipeInput {
        @Override public ItemStack getItem(int index) { return index == 0 ? wafer : index == 1 ? extra : mask; }
        @Override public int size() { return 3; }
    }

    static final MapCodec<LithographyRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Portion.CODEC.fieldOf("input").forGetter(LithographyRecipe::input),
            Portion.CODEC.optionalFieldOf("second").forGetter(LithographyRecipe::second),
            GameCodecs.ITEM.fieldOf("mask").forGetter(LithographyRecipe::mask),
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("energy").forGetter(LithographyRecipe::energy),
            ExtraCodecs.POSITIVE_INT.fieldOf("ticks").forGetter(LithographyRecipe::ticks),
            Codec.BOOL.optionalFieldOf("clean", false).forGetter(LithographyRecipe::clean),
            GameCodecs.STACK.fieldOf("result").forGetter(LithographyRecipe::result)).apply(i, LithographyRecipe::new));

    static final StreamCodec<RegistryFriendlyByteBuf, LithographyRecipe> STREAM_CODEC = StreamCodecs.composite(
            Portion.STREAM_CODEC, LithographyRecipe::input,
            ByteBufCodecs.optional(Portion.STREAM_CODEC), LithographyRecipe::second,
            ByteBufCodecs.holderRegistry(Registries.ITEM), LithographyRecipe::mask,
            ByteBufCodecs.VAR_INT, LithographyRecipe::energy,
            ByteBufCodecs.VAR_INT, LithographyRecipe::ticks,
            ByteBufCodecs.BOOL, LithographyRecipe::clean,
            GameCodecs.STACK_STREAM, LithographyRecipe::result,
            LithographyRecipe::new);

    private static Collection<RecipeHolder<?>> seen;
    private static List<RecipeHolder<LithographyRecipe>> found = List.of();

    /** Every lithography recipe known on this side. Both sides read the same files. */
    @SuppressWarnings("unchecked")
    public static synchronized Collection<RecipeHolder<LithographyRecipe>> all(World level) {
        // Hoppers ask often, so the list is picked out of all recipes only once for each load of the data.
        Collection<RecipeHolder<?>> loaded = Levels.getRecipeManager(level).getRecipes();
        if (loaded != seen) {
            found = loaded.stream().filter(h -> h.value() instanceof LithographyRecipe).map(h -> (RecipeHolder<LithographyRecipe>) (RecipeHolder<?>) h).toList();
            seen = loaded;
        }
        return found;
    }

    @Override public boolean matches(Input in, World level) {
        return input.isIn(in.wafer()) && Stacks.is(in.mask(), mask) && second.map(p -> p.isIn(in.extra())).orElse(in.extra().isEmpty());
    }
    @Override public ItemStack assemble(Input in, HolderLookup.Provider registries) { return result.copy(); }
    @Override public ItemStack getResultItem(HolderLookup.Provider registries) { return result; }
    /** Kept out of the recipe book, which cannot show it. */
    @Override public boolean isSpecial() { return true; }
    @Override public boolean showNotification() { return false; }
    @Override public String getGroup() { return ""; }
    @Override public RecipeSerializer<LithographyRecipe> getSerializer() { return Making.RECIPE_SERIALIZER.get(); }
    @Override public RecipeType<LithographyRecipe> getType() { return Making.RECIPE_TYPE.get(); }
    @Override public boolean canCraftInDimensions(int width, int height) { return true; }
}
