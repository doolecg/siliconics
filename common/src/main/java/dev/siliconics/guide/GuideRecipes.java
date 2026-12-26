package dev.siliconics.guide;

import dev.siliconics.Text;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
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
    private static @Nullable RecipeManager indexed;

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
        HolderLookup.Provider context = server.registryAccess();
        List<RecipeHolder<?>> found = new ArrayList<>();
        if (byId) {
            server.getRecipeManager().byKey(id).ifPresent(found::add);
        } else {
            index(server, context);
            BuiltInRegistries.ITEM.getOptional(id).ifPresent(item -> found.addAll(BY_RESULT.getOrDefault(item, List.of())));
        }
        List<Card> out = new ArrayList<>();
        for (RecipeHolder<?> holder : found) {
            Card card = card(holder.value(), context);
            if (card != null) out.add(card);
        }
        return out;
    }

    /** Which recipes make which item. Built once for each set of recipes, so that asking costs next to nothing. */
    private static void index(MinecraftServer server, HolderLookup.Provider context) {
        // A reload of data packs makes a new manager.
        RecipeManager now = server.getRecipeManager();
        if (now == indexed) return;
        BY_RESULT.clear();
        for (RecipeHolder<?> holder : now.getRecipes()) {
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
        List<Component> notes = recipe instanceof AbstractCookingRecipe cooking
                ? List.of(Component.translatable("siliconics.guide.seconds", Text.number(cooking.getCookingTime() / 20.0))) : List.of();
        List<List<ItemStack>> inputs = new ArrayList<>();
        for (Ingredient slot : slots) inputs.add(Arrays.stream(slot.getItems()).limit(ALTERNATIVES).toList());
        return new Card(type, recipe.getToastSymbol(), width, inputs, output, notes);
    }

    public static void write(RegistryFriendlyByteBuf buf, List<Card> cards) {
        buf.writeVarInt(cards.size());
        for (Card c : cards) {
            ResourceLocation.STREAM_CODEC.encode(buf, c.type());
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, c.station());
            buf.writeVarInt(c.width());
            buf.writeVarInt(c.inputs().size());
            for (List<ItemStack> slot : c.inputs()) ItemStack.OPTIONAL_LIST_STREAM_CODEC.encode(buf, slot);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, c.output());
            buf.writeVarInt(c.notes().size());
            for (Component note : c.notes()) ComponentSerialization.STREAM_CODEC.encode(buf, note);
        }
    }

    public static List<Card> read(RegistryFriendlyByteBuf buf) {
        List<Card> out = new ArrayList<>();
        for (int n = buf.readVarInt(); n > 0; n--) {
            ResourceLocation type = ResourceLocation.STREAM_CODEC.decode(buf);
            ItemStack station = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
            int width = buf.readVarInt();
            List<List<ItemStack>> inputs = new ArrayList<>();
            for (int i = buf.readVarInt(); i > 0; i--) inputs.add(ItemStack.OPTIONAL_LIST_STREAM_CODEC.decode(buf));
            ItemStack output = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
            List<Component> notes = new ArrayList<>();
            for (int i = buf.readVarInt(); i > 0; i--) notes.add(ComponentSerialization.STREAM_CODEC.decode(buf));
            out.add(new Card(type, station, width, inputs, output, notes));
        }
        return out;
    }
}
