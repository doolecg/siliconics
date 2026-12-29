package dev.siliconics.automation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Saves;
import dev.siliconics.Text;
import dev.siliconics.block.HandTool;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.InteractionResultHolder;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Results;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.UseOnContext;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.world.World;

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

    ConfigStick(ItemProperties properties) { super(properties); }

    @Override protected EnumActionResult apply(ItemStack stack, UseOnContext context) {
        EntityPlayer player = context.getPlayer();
        if (player == null || !(context.getLevel().getTileEntity(context.getClickedPos()) instanceof CableEntity c)) return EnumActionResult.PASS;
        CableEntity.Target t = c.target(player);
        if (t == null || !(t.part() instanceof PortPlate plate)) return EnumActionResult.PASS;
        if (player instanceof EntityPlayerMP p) {
            if (p.isSneaking()) copy(p, stack, plate);
            else paste(p, stack, plate);
        }
        return EnumActionResult.SUCCESS;
    }

    /** With a card in the other hand: sneaking copies it, otherwise the copied card is set up on it. */
    @Override public InteractionResultHolder<ItemStack> use(World level, EntityPlayer player, EnumHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private EnumActionResult used(World level, EntityPlayer player, EnumHand hand) {
        ItemStack stick = player.getHeldItem(hand);
        ItemStack card = player.getHeldItem(hand == EnumHand.MAIN_HAND ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND);
        if (!(card.getItem() instanceof CardItem)) return EnumActionResult.PASS;
        if (!(player instanceof EntityPlayerMP p)) return EnumActionResult.SUCCESS;
        if (p.isSneaking()) {
            Stacks.set(stick, Automation.COPY.get(), new Copy(false, List.of(entry(0, card))));
            Players.displayClientMessage(p, Text.of("config_stick.copied"), true);
        } else {
            Copy copy = Stacks.get(stick, Automation.COPY.get());
            Entry entry = copy == null ? null : copy.cards().stream().filter(e -> Stacks.is(card, e.card())).findFirst().orElse(null);
            if (entry == null) Players.displayClientMessage(p, Text.of("config_stick.blank"), true);
            // Modules written on a stack would be in every card of it.
            else if (card.getCount() > 1) Players.displayClientMessage(p, Text.of("config_stick.one_card"), true);
            else Players.displayClientMessage(p, Text.of(dress(p, card, entry) ? "config_stick.pasted" : "config_stick.missing"), true);
        }
        return EnumActionResult.SUCCESS;
    }

    private static Entry entry(int slot, ItemStack card) {
        return new Entry(slot, card.getItem(), CardItem.settings(card), CardItem.modules(card).stream().map(ItemStack::getItem).toList(),
                CardItem.sticks(card).stream().map(RecipeStick::read).filter(r -> r != null).toList(),
                CardItem.modules(card).stream().filter(FilterItem::is).map(Filter::of).toList());
    }

    public static void copy(EntityPlayerMP player, ItemStack stick, PortPlate plate) {
        if (!plate.allows(player, Right.VIEW)) { Players.displayClientMessage(player, Component.translatable("siliconics.refused.view"), true); return; }
        List<Entry> cards = new ArrayList<>();
        for (int i = 0; i < PortPlate.SLOTS; i++) if (!plate.card(i).isEmpty()) cards.add(entry(i, plate.card(i)));
        Stacks.set(stick, Automation.COPY.get(), new Copy(true, cards));
        Players.displayClientMessage(player, Text.of("config_stick.copied"), true);
    }

    public static void paste(EntityPlayerMP player, ItemStack stick, PortPlate plate) {
        Copy copy = Stacks.get(stick, Automation.COPY.get());
        if (copy == null) { Players.displayClientMessage(player, Text.of("config_stick.blank"), true); return; }
        if (!plate.allows(player, Right.MANAGE)) { Players.displayClientMessage(player, Component.translatable("siliconics.refused.manage"), true); return; }
        boolean all = true;
        for (Entry e : copy.cards()) {
            int slot = copy.whole() ? e.slot() : slotFor(plate, e.card());
            if (slot < 0 || slot >= PortPlate.SLOTS) { all = false; continue; }
            if (plate.card(slot).isEmpty()) {
                ItemStack card = take(player, s -> Stacks.is(s, e.card()));
                if (card.isEmpty()) { all = false; continue; }
                plate.cards().setInventorySlotContents(slot, card);
            }
            if (!Stacks.is(plate.card(slot), e.card())) { all = false; continue; }
            all &= dress(player, plate.card(slot), e);
        }
        plate.cardsChanged();
        Players.displayClientMessage(player, Text.of(all ? "config_stick.pasted" : "config_stick.missing"), true);
    }

    private static int slotFor(PortPlate plate, Item card) {
        for (int i = 0; i < PortPlate.CARDS; i++) if (Stacks.is(plate.card(i), card)) return i;
        for (int i = 0; i < PortPlate.CARDS; i++) if (plate.card(i).isEmpty()) return i;
        return -1;
    }

    /** Takes one matching item out of the player's inventory or card holder, or nothing. */
    private static ItemStack take(EntityPlayerMP player, Predicate<ItemStack> wanted) {
        for (int i = 0; i < player.inventory.getSizeInventory(); i++) {
            ItemStack stack = player.inventory.getStackInSlot(i);
            if (!stack.isEmpty() && wanted.test(stack)) return stack.splitStack(1);
        }
        return CardHolder.draw(player, wanted);
    }

    /** Sets a card up as copied. Modules and sticks only move between the card and the inventory. */
    private static boolean dress(EntityPlayerMP player, ItemStack card, Entry e) {
        boolean all = true;
        CardItem.set(card, e.settings());

        List<ItemStack> had = new ArrayList<>(CardItem.modules(card)), modules = new ArrayList<>();
        int filter = 0;
        for (Item wanted : e.modules()) {
            ItemStack found = had.stream().filter(s -> Stacks.is(s, wanted)).findFirst().orElse(null);
            if (found != null) had.remove(found);
            else found = take(player, s -> Stacks.is(s, wanted));
            // The filters are written in the order of their modules. Only one that was found can be written on.
            if (wanted instanceof FilterItem && filter < e.filters().size()) {
                Filter to = e.filters().get(filter++);
                if (!found.isEmpty()) to.write(found);
            }
            if (found.isEmpty()) all = false;
            else modules.add(found);
        }
        CardItem.setModules(card, modules);
        had.forEach(s -> Players.giveBack(player.inventory, s));

        if (((CardItem) card.getItem()).kind != CardKind.MACHINE) return all;
        List<ItemStack> old = new ArrayList<>(CardItem.sticks(card)), sticks = new ArrayList<>();
        for (Recipe recipe : e.sticks()) {
            // Without its modules the card has room for fewer.
            if (sticks.size() >= CardItem.samples(card)) { all = false; break; }
            ItemStack found = old.stream().filter(s -> recipe.equals(RecipeStick.read(s))).findFirst().orElse(null);
            if (found != null) old.remove(found);
            else found = take(player, s -> recipe.equals(RecipeStick.read(s)));
            if (found.isEmpty() && !take(player, s -> Stacks.is(s, RecipeStick.ITEM.get()) && RecipeStick.read(s) == null).isEmpty()) found = RecipeStick.write(recipe);
            if (found.isEmpty()) all = false;
            else sticks.add(found);
        }
        CardItem.setSticks(card, sticks);
        old.forEach(s -> Players.giveBack(player.inventory, s));
        return all;
    }
}
