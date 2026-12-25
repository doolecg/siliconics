package dev.siliconics.automation;

import dev.siliconics.mc.Results;
import net.minecraft.world.InteractionResultHolder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Saves;
import dev.siliconics.Text;
import dev.siliconics.block.HandTool;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.security.Right;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Copies the cards of a plate, or one card, and sets others up the same way from what the player carries. */
public final class ConfigStick extends HandTool {
    /** One card as the stick remembers it. {@code filters} is what is written on its filters, in the order of the modules. */
    public record Entry(int slot, Item card, CardSettings settings, List<Item> modules, List<Recipe> sticks, List<Filter> filters) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("slot").forGetter(Entry::slot),
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("card").forGetter(Entry::card),
                CardSettings.CODEC.fieldOf("settings").forGetter(Entry::settings),
                Saves.list(BuiltInRegistries.ITEM.byNameCodec()).fieldOf("modules").forGetter(Entry::modules),
                RecipeStick.CODEC.listOf().fieldOf("sticks").forGetter(Entry::sticks),
                Filter.CODEC.listOf().optionalFieldOf("filters", List.of()).forGetter(Entry::filters)).apply(i, Entry::new));
    }

    /** What is on a stick: a whole plate, or a single card. */
    public record Copy(boolean whole, List<Entry> cards) {
        static final Codec<Copy> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.fieldOf("whole").forGetter(Copy::whole), Saves.list(Entry.CODEC).fieldOf("cards").forGetter(Copy::cards)).apply(i, Copy::new));
    }

    ConfigStick(Properties properties) { super(properties); }

    @Override protected InteractionResult apply(ItemStack stack, UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof CableEntity c)) return InteractionResult.PASS;
        CableEntity.Target t = c.target(player);
        if (t == null || !(t.part() instanceof PortPlate plate)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) {
            if (p.isSecondaryUseActive()) copy(p, stack, plate);
            else paste(p, stack, plate);
        }
        return InteractionResult.SUCCESS;
    }

    /** With a card in the other hand: sneaking copies it, otherwise the copied card is set up on it. */
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private InteractionResult used(Level level, Player player, InteractionHand hand) {
        ItemStack stick = player.getItemInHand(hand);
        ItemStack card = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!(card.getItem() instanceof CardItem)) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        if (p.isSecondaryUseActive()) {
            stick.set(Automation.COPY.get(), new Copy(false, List.of(entry(0, card))));
            p.displayClientMessage(Text.of("config_stick.copied"), true);
        } else {
            Copy copy = stick.get(Automation.COPY.get());
            Entry entry = copy == null ? null : copy.cards().stream().filter(e -> card.is(e.card())).findFirst().orElse(null);
            if (entry == null) p.displayClientMessage(Text.of("config_stick.blank"), true);
            // Modules written on a stack would be in every card of it.
            else if (card.getCount() > 1) p.displayClientMessage(Text.of("config_stick.one_card"), true);
            else p.displayClientMessage(Text.of(dress(p, card, entry) ? "config_stick.pasted" : "config_stick.missing"), true);
        }
        return InteractionResult.SUCCESS;
    }

    private static Entry entry(int slot, ItemStack card) {
        return new Entry(slot, card.getItem(), CardItem.settings(card), CardItem.modules(card).stream().map(ItemStack::getItem).toList(),
                CardItem.sticks(card).stream().map(RecipeStick::read).filter(r -> r != null).toList(),
                CardItem.modules(card).stream().filter(FilterItem::is).map(Filter::of).toList());
    }

    public static void copy(ServerPlayer player, ItemStack stick, PortPlate plate) {
        if (!plate.allows(player, Right.VIEW)) { player.displayClientMessage(Component.translatable("siliconics.refused.view"), true); return; }
        List<Entry> cards = new ArrayList<>();
        for (int i = 0; i < PortPlate.SLOTS; i++) if (!plate.card(i).isEmpty()) cards.add(entry(i, plate.card(i)));
        stick.set(Automation.COPY.get(), new Copy(true, cards));
        player.displayClientMessage(Text.of("config_stick.copied"), true);
    }

    public static void paste(ServerPlayer player, ItemStack stick, PortPlate plate) {
        Copy copy = stick.get(Automation.COPY.get());
        if (copy == null) { player.displayClientMessage(Text.of("config_stick.blank"), true); return; }
        if (!plate.allows(player, Right.MANAGE)) { player.displayClientMessage(Component.translatable("siliconics.refused.manage"), true); return; }
        boolean all = true;
        for (Entry e : copy.cards()) {
            int slot = copy.whole() ? e.slot() : slotFor(plate, e.card());
            if (slot < 0 || slot >= PortPlate.SLOTS) { all = false; continue; }
            if (plate.card(slot).isEmpty()) {
                ItemStack card = take(player, s -> s.is(e.card()));
                if (card.isEmpty()) { all = false; continue; }
                plate.cards().setItem(slot, card);
            }
            if (!plate.card(slot).is(e.card())) { all = false; continue; }
            all &= dress(player, plate.card(slot), e);
        }
        plate.cardsChanged();
        player.displayClientMessage(Text.of(all ? "config_stick.pasted" : "config_stick.missing"), true);
    }

    private static int slotFor(PortPlate plate, Item card) {
        for (int i = 0; i < PortPlate.CARDS; i++) if (plate.card(i).is(card)) return i;
        for (int i = 0; i < PortPlate.CARDS; i++) if (plate.card(i).isEmpty()) return i;
        return -1;
    }

    /** Takes one matching item out of the player's inventory or card holder, or nothing. */
    private static ItemStack take(ServerPlayer player, Predicate<ItemStack> wanted) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.isEmpty() && wanted.test(stack)) return stack.split(1);
        }
        return CardHolder.draw(player, wanted);
    }

    /** Sets a card up as copied. Modules and sticks only move between the card and the inventory. */
    private static boolean dress(ServerPlayer player, ItemStack card, Entry e) {
        boolean all = true;
        CardItem.set(card, e.settings());

        List<ItemStack> had = new ArrayList<>(CardItem.modules(card)), modules = new ArrayList<>();
        int filter = 0;
        for (Item wanted : e.modules()) {
            ItemStack found = had.stream().filter(s -> s.is(wanted)).findFirst().orElse(null);
            if (found != null) had.remove(found);
            else found = take(player, s -> s.is(wanted));
            // The filters are written in the order of their modules. Only one that was found can be written on.
            if (wanted instanceof FilterItem && filter < e.filters().size()) {
                Filter to = e.filters().get(filter++);
                if (!found.isEmpty()) to.write(found);
            }
            if (found.isEmpty()) all = false;
            else modules.add(found);
        }
        CardItem.setModules(card, modules);
        had.forEach(s -> player.getInventory().placeItemBackInInventory(s));

        if (((CardItem) card.getItem()).kind != CardKind.MACHINE) return all;
        List<ItemStack> old = new ArrayList<>(CardItem.sticks(card)), sticks = new ArrayList<>();
        for (Recipe recipe : e.sticks()) {
            // Without its modules the card has room for fewer.
            if (sticks.size() >= CardItem.samples(card)) { all = false; break; }
            ItemStack found = old.stream().filter(s -> recipe.equals(RecipeStick.read(s))).findFirst().orElse(null);
            if (found != null) old.remove(found);
            else found = take(player, s -> recipe.equals(RecipeStick.read(s)));
            if (found.isEmpty() && !take(player, s -> s.is(RecipeStick.ITEM.get()) && RecipeStick.read(s) == null).isEmpty()) found = RecipeStick.write(recipe);
            if (found.isEmpty()) all = false;
            else sticks.add(found);
        }
        CardItem.setSticks(card, sticks);
        old.forEach(s -> player.getInventory().placeItemBackInInventory(s));
        return all;
    }
}
