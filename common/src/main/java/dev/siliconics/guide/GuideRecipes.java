package dev.siliconics.guide;

import dev.siliconics.Text;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.display.FurnaceRecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.item.crafting.display.SmithingRecipeDisplay;
import net.minecraft.world.item.crafting.display.StonecutterRecipeDisplay;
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
    public record Card(Identifier type, ItemStack station, int width, List<List<ItemStack>> inputs, ItemStack output, List<Component> notes) {}

    /** More alternatives than this for one slot are not sent. */
    private static final int ALTERNATIVES = 32;

    private static final Map<Identifier, Function<Recipe<?>, @Nullable Card>> OWN = new HashMap<>();
    private static final Map<Item, List<RecipeHolder<?>>> BY_RESULT = new HashMap<>();
    private static @Nullable RecipeManager indexed;

    private GuideRecipes() {}

    /**
     * Draws the recipes of a type that the game cannot describe itself, such as lithography. Call during feature registration.
     *
     * @param type   id of the recipe type, such as {@code siliconics:lithography}
     * @param drawer the card of one recipe, or null to leave it out
     */
    public static void register(Identifier type, Function<Recipe<?>, @Nullable Card> drawer) {
        OWN.put(type, drawer);
        indexed = null;
    }

    /** The cards of one recipe, or of every recipe that makes an item. */
    public static List<Card> cards(MinecraftServer server, boolean byId, Identifier id) {
        ContextMap context = SlotDisplayContext.fromLevel(server.overworld());
        List<RecipeHolder<?>> found = new ArrayList<>();
        if (byId) {
            server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, id)).ifPresent(found::add);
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
    private static void index(MinecraftServer server, ContextMap context) {
        // A reload of data packs makes a new manager.
        RecipeManager now = server.getRecipeManager();
        if (now == indexed) return;
        BY_RESULT.clear();
        for (RecipeHolder<?> holder : now.getRecipes()) {
            ItemStack made = result(holder.value(), context);
            if (!made.isEmpty()) BY_RESULT.computeIfAbsent(made.getItem(), i -> new ArrayList<>()).add(holder);
        }
        BY_RESULT.values().forEach(list -> list.sort(Comparator.comparing(h -> h.id().identifier().toString())));
        indexed = now;
    }

    private static @Nullable Function<Recipe<?>, @Nullable Card> own(Recipe<?> recipe) {
        Identifier type = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
        return type == null ? null : OWN.get(type);
    }

    private static ItemStack result(Recipe<?> recipe, ContextMap context) {
        var drawer = own(recipe);
        if (drawer != null) {
            Card card = drawer.apply(recipe);
            return card == null ? ItemStack.EMPTY : card.output();
        }
        List<RecipeDisplay> displays = recipe.display();
        return displays.isEmpty() ? ItemStack.EMPTY : displays.getFirst().result().resolveForFirstStack(context);
    }

    private static @Nullable Card card(Recipe<?> recipe, ContextMap context) {
        var drawer = own(recipe);
        if (drawer != null) return drawer.apply(recipe);
        Identifier type = BuiltInRegistries.RECIPE_TYPE.getKey(recipe.getType());
        List<RecipeDisplay> displays = recipe.display();
        if (type == null || displays.isEmpty()) return null;
        RecipeDisplay display = displays.getFirst();
        List<SlotDisplay> slots;
        int width;
        List<Component> notes = List.of();
        switch (display) {
            case ShapedCraftingRecipeDisplay d -> { slots = d.ingredients(); width = d.width(); }
            case ShapelessCraftingRecipeDisplay d -> { slots = d.ingredients(); width = Math.min(3, (int) Math.ceil(Math.sqrt(slots.size()))); }
            case FurnaceRecipeDisplay d -> {
                slots = List.of(d.ingredient());
                width = 1;
                notes = List.of(Component.translatable("siliconics.guide.seconds", Text.number(d.duration() / 20.0)));
            }
            case StonecutterRecipeDisplay d -> { slots = List.of(d.input()); width = 1; }
            case SmithingRecipeDisplay d -> { slots = List.of(d.template(), d.base(), d.addition()); width = 3; }
            default -> { return null; }
        }
        List<List<ItemStack>> inputs = new ArrayList<>();
        for (SlotDisplay slot : slots) inputs.add(slot.resolveForStacks(context).stream().limit(ALTERNATIVES).toList());
        return new Card(type, display.craftingStation().resolveForFirstStack(context), width, inputs, display.result().resolveForFirstStack(context), notes);
    }

    public static void write(RegistryFriendlyByteBuf buf, List<Card> cards) {
        buf.writeVarInt(cards.size());
        for (Card c : cards) {
            Identifier.STREAM_CODEC.encode(buf, c.type());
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
            Identifier type = Identifier.STREAM_CODEC.decode(buf);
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
