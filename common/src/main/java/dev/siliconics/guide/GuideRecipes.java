package dev.siliconics.guide;

import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ComponentSerialization;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.HolderLookup;
import dev.siliconics.mc.Recipe;
import dev.siliconics.mc.RecipeHolder;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.ShapedRecipe;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.FurnaceRecipes;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.oredict.OreDictionary;
import org.jspecify.annotations.Nullable;

/**
 * Turns the game's recipes into cards the book can draw. The client of this version does not hold the recipes, so the server does
 * this and sends the cards.
 */
public final class GuideRecipes {
    /**
     * One recipe as drawn.
     *
     * @param type    the recipe type
     * @param station the block or machine that makes it, shown as an icon with its name
     * @param width   how many input slots stand in a row
     * @param inputs  for each slot the stacks it accepts; an empty list is an empty slot
     * @param notes   lines under the slots, such as time or energy
     */
    public record Card(ResourceLocation type, ItemStack station, int width, List<List<ItemStack>> inputs, ItemStack output, List<Component> notes) {}

    /** More alternatives than this for one slot are not sent. */
    private static final int ALTERNATIVES = 32;

    private static final Map<ResourceLocation, Function<Recipe<?>, @Nullable Card>> OWN = new HashMap<>();
    private static final Map<Item, List<RecipeHolder<?>>> BY_RESULT = new HashMap<>();
    /** The list of recipes that was sorted last. It is another object once a recipe changes. */
    private static @Nullable Object indexed;

    private GuideRecipes() {}

    /**
     * Draws the recipes of a type that the game cannot describe itself, such as lithography. Call during feature registration.
     *
     * @param type   id of the recipe type, such as {@code siliconics:lithography}
     * @param drawer the card of one recipe, or null to leave it out
     */
    public static void register(ResourceLocation type, Function<Recipe<?>, @Nullable Card> drawer) {
        OWN.put(type, drawer);
        indexed = null;
    }

    /** The cards of one recipe, or of every recipe that makes an item. */
    public static List<Card> cards(MinecraftServer server, boolean byId, ResourceLocation id) {
        HolderLookup.Provider context = Servers.registryAccess(server);
        List<RecipeHolder<?>> found = new ArrayList<>();
        if (byId) {
            Servers.getRecipeManager(server).byKey(id).ifPresent(found::add);
        } else {
            index(server, context);
            BuiltInRegistries.ITEM.getOptional(id).ifPresent(item -> found.addAll(BY_RESULT.getOrDefault(item, List.of())));
        }
        List<Card> out = new ArrayList<>();
        for (RecipeHolder<?> holder : found) {
            Card card = card(holder.value(), context);
            if (card != null) out.add(card);
        }
        if (!byId) BuiltInRegistries.ITEM.getOptional(id).ifPresent(item -> smelted(item, out));
        return out;
    }

    /** What a furnace makes is a list of its own in this version, without ids. */
    private static void smelted(Item item, List<Card> out) {
        for (var e : FurnaceRecipes.instance().getSmeltingList().entrySet()) {
            if (e.getValue().getItem() != item) continue;
            NonNullList<ItemStack> from = NonNullList.create();
            if (e.getKey().getMetadata() == OreDictionary.WILDCARD_VALUE && e.getKey().getHasSubtypes()) e.getKey().getItem().getSubItems(net.minecraft.creativetab.CreativeTabs.SEARCH, from);
            else from.add(new ItemStack(e.getKey().getItem(), 1, e.getKey().getMetadata() == OreDictionary.WILDCARD_VALUE ? 0 : e.getKey().getMetadata()));
            if (!from.isEmpty()) out.add(new Card(new ResourceLocation("smelting"), new ItemStack(Blocks.FURNACE), 1, List.of(from.stream().limit(ALTERNATIVES).toList()), e.getValue(), List.of()));
        }
    }

    /** Which recipes make which item. Built once for each set of recipes, so that asking costs next to nothing. */
    private static void index(MinecraftServer server, HolderLookup.Provider context) {
        var now = Servers.getRecipeManager(server).getRecipes();
        if (now == indexed) return;
        BY_RESULT.clear();
        for (RecipeHolder<?> holder : now) {
            ItemStack made = result(holder.value(), context);
            if (!made.isEmpty()) BY_RESULT.computeIfAbsent(made.getItem(), i -> new ArrayList<>()).add(holder);
        }
        BY_RESULT.values().forEach(list -> list.sort(Comparator.comparing(h -> h.id().toString())));
        indexed = now;
    }

    private static @Nullable Function<Recipe<?>, @Nullable Card> own(Recipe<?> recipe) {
        ResourceLocation type = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
        return type == null ? null : OWN.get(type);
    }

    private static ItemStack result(Recipe<?> recipe, HolderLookup.Provider context) {
        var drawer = own(recipe);
        if (drawer != null) {
            Card card = drawer.apply(recipe);
            return card == null ? ItemStack.EMPTY : card.output();
        }
        return recipe.getResultItem(context);
    }

    private static @Nullable Card card(Recipe<?> recipe, HolderLookup.Provider context) {
        var drawer = own(recipe);
        if (drawer != null) return drawer.apply(recipe);
        ResourceLocation type = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
        List<Ingredient> slots = recipe.getIngredients();
        ItemStack output = recipe.getResultItem(context);
        if (type == null || slots.isEmpty() || output.isEmpty()) return null;
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : Math.min(3, (int) Math.ceil(Math.sqrt(slots.size())));
        List<List<ItemStack>> inputs = new ArrayList<>();
        for (Ingredient slot : slots) inputs.add(Arrays.stream(slot.getMatchingStacks()).limit(ALTERNATIVES).toList());
        return new Card(type, recipe.getToastSymbol(), width, inputs, output, List.of());
    }

    public static void write(RegistryFriendlyByteBuf buf, List<Card> cards) {
        buf.writeVarInt(cards.size());
        for (Card c : cards) {
            GameCodecs.ID_STREAM.encode(buf, c.type());
            GameCodecs.STACK_STREAM.encode(buf, c.station());
            buf.writeVarInt(c.width());
            buf.writeVarInt(c.inputs().size());
            for (List<ItemStack> slot : c.inputs()) GameCodecs.STACK_LIST_STREAM.encode(buf, slot);
            GameCodecs.STACK_STREAM.encode(buf, c.output());
            buf.writeVarInt(c.notes().size());
            for (Component note : c.notes()) ComponentSerialization.STREAM_CODEC.encode(buf, note);
        }
    }

    public static List<Card> read(RegistryFriendlyByteBuf buf) {
        List<Card> out = new ArrayList<>();
        for (int n = buf.readVarInt(); n > 0; n--) {
            ResourceLocation type = GameCodecs.ID_STREAM.decode(buf);
            ItemStack station = GameCodecs.STACK_STREAM.decode(buf);
            int width = buf.readVarInt();
            List<List<ItemStack>> inputs = new ArrayList<>();
            for (int i = buf.readVarInt(); i > 0; i--) inputs.add(GameCodecs.STACK_LIST_STREAM.decode(buf));
            ItemStack output = GameCodecs.STACK_STREAM.decode(buf);
            List<Component> notes = new ArrayList<>();
            for (int i = buf.readVarInt(); i > 0; i--) notes.add(ComponentSerialization.STREAM_CODEC.decode(buf));
            out.add(new Card(type, station, width, inputs, output, notes));
        }
        return out;
    }
}
