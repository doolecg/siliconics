package dev.siliconics.making;

import dev.siliconics.computer.DriveItem;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeBookCategories;
import net.minecraft.world.item.crafting.RecipeBookCategory;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

/**
 * One job of the lithography machine, read from a data file.
 *
 * @param second a material used up beside the wafer. Without one the material slot must be empty.
 * @param mask   chooses the job and is not used up
 * @param energy FE for the whole job
 * @param ticks  how long the job takes with enough power
 * @param clean  whether the machine has to stand in a clean room
 */
public record LithographyRecipe(Portion input, Optional<Portion> second, Holder<Item> mask, int energy, int ticks, boolean clean, ItemStackTemplate result)
        implements Recipe<LithographyRecipe.Input> {

    public record Portion(Ingredient ingredient, int count) {
        static final Codec<Portion> CODEC = RecordCodecBuilder.create(i -> i.group(
                Ingredient.CODEC.fieldOf("item").forGetter(Portion::ingredient),
                ExtraCodecs.intRange(1, 64).optionalFieldOf("count", 1).forGetter(Portion::count)).apply(i, Portion::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Portion> STREAM_CODEC = StreamCodec.composite(
                Ingredient.CONTENTS_STREAM_CODEC, Portion::ingredient, ByteBufCodecs.VAR_INT, Portion::count, Portion::new);

        /** A drive that still holds something would lose it, so only an empty one will do. */
        boolean takes(ItemStack stack) { return ingredient.test(stack) && DriveItem.empty(stack); }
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
            Item.CODEC.fieldOf("mask").forGetter(LithographyRecipe::mask),
            ExtraCodecs.NON_NEGATIVE_INT.fieldOf("energy").forGetter(LithographyRecipe::energy),
            ExtraCodecs.POSITIVE_INT.fieldOf("ticks").forGetter(LithographyRecipe::ticks),
            Codec.BOOL.optionalFieldOf("clean", false).forGetter(LithographyRecipe::clean),
            ItemStackTemplate.CODEC.fieldOf("result").forGetter(LithographyRecipe::result)).apply(i, LithographyRecipe::new));

    static final StreamCodec<RegistryFriendlyByteBuf, LithographyRecipe> STREAM_CODEC = StreamCodec.composite(
            Portion.STREAM_CODEC, LithographyRecipe::input,
            ByteBufCodecs.optional(Portion.STREAM_CODEC), LithographyRecipe::second,
            Item.STREAM_CODEC, LithographyRecipe::mask,
            ByteBufCodecs.VAR_INT, LithographyRecipe::energy,
            ByteBufCodecs.VAR_INT, LithographyRecipe::ticks,
            ByteBufCodecs.BOOL, LithographyRecipe::clean,
            ItemStackTemplate.STREAM_CODEC, LithographyRecipe::result,
            LithographyRecipe::new);

    /** The recipes the server sent, which is all a client knows of them. */
    private static volatile Collection<RecipeHolder<LithographyRecipe>> received = List.of();

    private static Collection<RecipeHolder<?>> seen;
    private static List<RecipeHolder<LithographyRecipe>> found = List.of();

    public static void received(RecipeMap map) { received(map.byType(Making.RECIPE_TYPE.get())); }
    public static void received(Collection<RecipeHolder<LithographyRecipe>> all) { received = all; }
    public static Collection<RecipeHolder<LithographyRecipe>> received() { return received; }

    /** Every lithography recipe known on this side. */
    @SuppressWarnings("unchecked")
    public static Collection<RecipeHolder<LithographyRecipe>> all(Level level) {
        if (!(level instanceof ServerLevel server)) return received;
        // Hoppers ask often, so the list is picked out of all recipes only once for each load of the data.
        Collection<RecipeHolder<?>> loaded = server.recipeAccess().getRecipes();
        if (loaded != seen) {
            found = loaded.stream().filter(h -> h.value() instanceof LithographyRecipe).map(h -> (RecipeHolder<LithographyRecipe>) (RecipeHolder<?>) h).toList();
            seen = loaded;
        }
        return found;
    }

    @Override public boolean matches(Input in, Level level) {
        return input.isIn(in.wafer()) && in.mask().is(mask) && second.map(p -> p.isIn(in.extra())).orElse(in.extra().isEmpty());
    }
    @Override public ItemStack assemble(Input in) { return result.create(); }
    /** Kept out of the recipe book, which cannot show it. */
    @Override public boolean isSpecial() { return true; }
    @Override public boolean showNotification() { return false; }
    @Override public String group() { return ""; }
    @Override public RecipeSerializer<LithographyRecipe> getSerializer() { return Making.RECIPE_SERIALIZER.get(); }
    @Override public RecipeType<LithographyRecipe> getType() { return Making.RECIPE_TYPE.get(); }
    @Override public PlacementInfo placementInfo() { return PlacementInfo.NOT_PLACEABLE; }
    @Override public RecipeBookCategory recipeBookCategory() { return RecipeBookCategories.CRAFTING_MISC; }
}
