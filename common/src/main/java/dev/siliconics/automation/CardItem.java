package dev.siliconics.automation;

import dev.siliconics.mc.Lookups;
import org.jspecify.annotations.Nullable;
import dev.siliconics.mc.Results;
import net.minecraft.world.InteractionResultHolder;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Platform;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.RegistryAccess;
import dev.siliconics.mc.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import dev.siliconics.mc.ItemContainerContents;
import net.minecraft.world.level.Level;

/** A card for a port plate. Its settings, modules and recipe sticks are data on the stack. */
public final class CardItem extends Item {
    public static final int MODULES = 4, STICKS = 9, MOST_STICKS = STICKS * (1 + MODULES);

    /** The colour a channel is known by. Channels are the numbered VLANs, and each number has one dye. */
    public static Component channel(int vlan) {
        return vlan == 0 ? Text.of("plate.channel.any") : Component.translatable("color.minecraft." + DyeColor.byId(vlan - 1).getName());
    }

    public final CardKind kind;

    CardItem(Properties properties, CardKind kind) {
        super(properties);
        this.kind = kind;
    }

    public static CardSettings settings(ItemStack card) { return card.getOrDefault(Automation.SETTINGS.get(), CardSettings.DEFAULT); }
    public static void set(ItemStack card, CardSettings settings) {
        if (settings.equals(CardSettings.DEFAULT)) card.remove(Automation.SETTINGS.get());
        else card.set(Automation.SETTINGS.get(), settings);
    }

    public static List<ItemStack> modules(ItemStack card) { return items(card, Automation.MODULES.get()); }
    public static void setModules(ItemStack card, List<ItemStack> modules) { put(card, Automation.MODULES.get(), modules); }
    public static List<ItemStack> sticks(ItemStack card) { return items(card, Automation.STICKS.get()); }
    public static void setSticks(ItemStack card, List<ItemStack> sticks) { put(card, Automation.STICKS.get(), sticks); }

    private static List<ItemStack> items(ItemStack card, DataComponentType<ItemContainerContents> type) {
        return card.getOrDefault(type, ItemContainerContents.EMPTY).nonEmptyStream().map(ItemStack::copy).toList();
    }
    private static void put(ItemStack card, DataComponentType<ItemContainerContents> type, List<ItemStack> items) {
        if (items.stream().allMatch(ItemStack::isEmpty)) card.remove(type);
        else card.set(type, ItemContainerContents.fromItems(items));
    }

    public static int count(ItemStack card, Item module) {
        int n = 0;
        for (ItemStack m : modules(card)) if (m.is(module)) n++;
        return n;
    }

    /** Parts in 96 of its most that a card moves with no module, one, two and so on. These are the steps players know from AE2. */
    private static final int[] STEPS = {1, 8, 32, 64, 96};
    private static long part(long most, int modules) { return Math.max(1, most * STEPS[Math.min(modules, STEPS.length - 1)] / 96); }
    /** Modules that let the card move more. A world card and a machine card run more often with speed modules instead. */
    private int strength(ItemStack card) {
        int stacks = count(card, Automation.STACK_MODULE.get());
        return kind == CardKind.WORLD || kind == CardKind.MACHINE ? stacks : stacks + count(card, Automation.SPEED_MODULE.get());
    }
    /** What one run of this card may move: things, or thousandths of a bucket for a fluid card. */
    public static long perRun(ItemStack card) {
        if (!(card.getItem() instanceof CardItem c)) return 0;
        return part((c.kind == CardKind.FLUID ? Automation.FLUID_MOST : Automation.ITEMS_MOST).get(), c.strength(card));
    }
    /** FE a power card moves each tick at most, in a plate or a world port. */
    public static long fePerTick(ItemStack card) {
        long most = (card.is(Automation.ADVANCED_POWER_CARD.get()) ? Automation.ADVANCED_POWER_MOST : Automation.POWER_MOST).get();
        return card.getItem() instanceof CardItem c ? part(most, c.strength(card)) : 0;
    }
    /** What the best card of all moves, whichever that is on this server. */
    public static long mostFePerTick() { return Math.max(Automation.POWER_MOST.get(), Automation.ADVANCED_POWER_MOST.get()); }
    public static boolean isPower(ItemStack stack) { return stack.getItem() instanceof CardItem c && c.kind == CardKind.POWER; }

    /** How many samples of its filter a card reads, or how many sticks a machine card holds. */
    public static int samples(ItemStack card) { return CardSettings.SAMPLES * (1 + count(card, Automation.EXTRA_FILTER_MODULE.get())); }

    /** Whether the card ignores the extra data of things. */
    static boolean fuzzy(ItemStack card) { return settings(card).kindOnly() && count(card, Automation.FUZZY_MODULE.get()) > 0; }

    /** Whether the filter of a card lets this through. A card in a plate remembers its {@link CardRule} instead. */
    public static boolean passes(ItemStack card, ResKey key) {
        return new CardRule(card).passes(key);
    }
    static boolean same(ResKey sample, ResKey key, boolean kindOnly) {
        return kindOnly ? sample.kind() == key.kind() && sample.id().equals(key.id()) : sample.equals(key);
    }

    /** Opens the settings of the card in the hand. Sneaking gets past whatever the player looks at. */
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private InteractionResult used(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer p) {
            ItemStack card = p.getItemInHand(hand);
            Platform.GET.openMenu(p, new SimpleMenuProvider((id, inventory, who) -> new PlateMenu(id, inventory, hand), card.getHoverName()),
                    buf -> PlateMenu.open(buf, hand, p));
        }
        return InteractionResult.SUCCESS;
    }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        lines.accept(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.GRAY));
        if (kind == CardKind.POWER) lines.accept(Text.of("card.power", Text.count(fePerTick(stack))).copy().withStyle(ChatFormatting.GRAY));
        lines.accept(Text.of("card.configure").copy().withStyle(ChatFormatting.DARK_GRAY));
        if (!stack.has(Automation.SETTINGS.get())) return;
        CardSettings s = settings(stack);
        if (!kind.modes().isEmpty()) lines.accept(Component.translatable(kind.modeKey(s.mode())).withStyle(ChatFormatting.AQUA));
        if (kind == CardKind.REDSTONE) lines.accept(Text.of("card.channel", s.amount()).copy().withStyle(ChatFormatting.GRAY));
        if (s.priority() != 0) lines.accept(Text.of("plate.priority", s.priority()).copy().withStyle(ChatFormatting.GRAY));
        if (s.vlan() != 0) lines.accept(Text.of("plate.channel", channel(s.vlan())).copy().withStyle(ChatFormatting.GRAY));
        if (kind.filtered() && (Object) Lookups.of(context) instanceof RegistryAccess registries) {
            for (ResKey key : s.filter().stream().limit(CardSettings.SAMPLES).toList()) lines.accept(Keys.in(registries).name(key).copy().withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
