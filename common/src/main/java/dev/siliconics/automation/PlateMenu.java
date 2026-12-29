package dev.siliconics.automation;

import dev.siliconics.Keys;
import dev.siliconics.core.CableType;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.cron.Task;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ComponentSerialization;
import dev.siliconics.mc.Container;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Menus;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.mc.SimpleMenuProvider;
import dev.siliconics.mc.Stacks;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.Networks;
import dev.siliconics.network.RunInfo;
import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import org.jspecify.annotations.Nullable;

/**
 * The screen of a port plate: its cards, and the settings, modules and recipe sticks of the chosen one. A tab for each cable
 * holds the cards that keep to it. The same screen without the tabs and cards sets up a card in the hand.
 */
public final class PlateMenu extends SyncedMenu {
    public static final int SELECT = 0, MODE = 1, DENY = 2, KIND_ONLY = 3, AMOUNT = 4, PRIORITY = 5, SIDE = 6,
            REDSTONE = 7, VLAN = 8, FILTER = 9, BLOCKING = 10, MAKER = 11, TAB = 12, USE = 13, PUSH = 14, PULL = 15, NAME = 16, ORDER = 17, TAKE = 18, SET_FILTER = 19, SAMPLE = 20;
    /** Where the rows of slots start in the window. */
    /** Wide enough for a row with the six modes of an item card. */
    public static final int WIDTH = 248, LEFT = Layout.MARGIN, STICK_X = Layout.playerX(WIDTH) - 1;
    /** The rows of the window from the top: the cables, the cards, the modes, the filter, the settings of the filter, the amount, the priority and the channel. */
    public static final int TABS_Y = Layout.TOP, CARD_Y = TABS_Y + Layout.BUTTON + Layout.GAP, MODE_Y = CARD_Y + Layout.SLOT + Layout.GAP, STICK_Y = MODE_Y + Layout.BUTTON + Layout.GAP,
            RULE_Y = STICK_Y + Layout.SLOT + Layout.GAP, AMOUNT_Y = RULE_Y + Layout.BUTTON + Layout.GAP, PRIORITY_Y = AMOUNT_Y + Layout.BUTTON + Layout.GAP, CHANNEL_Y = PRIORITY_Y + Layout.BUTTON + Layout.GAP,
            MODULE_Y = AMOUNT_Y - Layout.GAP - Layout.SLOT, PLAYER_Y = Layout.playerY(CHANNEL_Y + Layout.DENSE);
    /** Where the slots of a carried card holder lie, in a panel left of the window. */
    public static final int HOLDER_X = -58, HOLDER_Y = MODE_Y, HOLDER_WIDE = 3;
    /** The first slot of a holder, after those of the cards, modules and sticks. */
    private static final int HOLDER_AT = PortPlate.CARDS + CardItem.MODULES + CardItem.MOST_STICKS;

    /** One cable of the plate. {@code group} is its group of cards, {@code colour} a dye or -1, and a cable that was cut has no type. */
    public record Tab(int group, @Nullable CableType type, int colour, Component to) {}

    private final @Nullable PortPlate plate;
    /** The hand with the card, or null for a plate. */
    public final @Nullable EnumHand hand;
    private final ItemStack held;
    private final boolean server;
    /** How far everything below the tabs moves up where there are none. */
    public final int up;
    /** Whether the player carries a card holder, whose slots are then part of this screen. */
    public final boolean holder;
    public int tab;
    public List<Tab> tabs = List.of();
    /** How many cards the settings apply to. */
    public int count = 1;

    /** Client side: whether the screen shows its second page, which holds the modules. */
    public boolean more;
    /** Client side: which nine of a longer filter, or of many sticks, are shown. */
    public int page;
    public int selected;
    /** The kind of the chosen card, or null if its slot is empty. */
    public @Nullable CardKind kind;
    public CardSettings settings = CardSettings.DEFAULT;
    /** What the filter slots show. */
    public List<ItemStack> filter = List.of();
    public int capacity = CardSettings.SAMPLES;
    /** The side of the block the plate lies on, or null for a card in the hand. */
    public @Nullable EnumFacing own;
    public PortPlate.Light light = PortPlate.Light.CUT;
    /** Why the chosen card moved nothing at its last run. */
    public Why why = Why.WORKED;
    public Component target = Component.empty();
    /** The name by which tasks of a computer know the plate, or empty. */
    public String name = "";

    /** What the client needs to know before it makes its copy. */
    static void open(RegistryFriendlyByteBuf buf, @Nullable EnumHand hand, EntityPlayer player) {
        buf.writeByte(hand == null ? 0 : 1 + hand.ordinal());
        buf.writeBoolean(!CardHolder.find(player).isEmpty());
    }

    /** The client's copy. */
    public PlateMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) { this(id, inventory, null, hand(extra.readByte()), false, extra.readBoolean()); }
    public PlateMenu(int id, InventoryPlayer inventory, PortPlate plate) { this(id, inventory, plate, null, true, !CardHolder.find(inventory.player).isEmpty()); }
    /** For the card in a hand. */
    public PlateMenu(int id, InventoryPlayer inventory, EnumHand hand) { this(id, inventory, null, hand, true, !CardHolder.find(inventory.player).isEmpty()); }

    private static @Nullable EnumHand hand(int at) { return at == 0 ? null : EnumHand.values()[at - 1]; }

    private PlateMenu(int id, InventoryPlayer inventory, @Nullable PortPlate plate, @Nullable EnumHand hand, boolean server, boolean holder) {
        super(Automation.PLATE_MENU.get(), id, inventory);
        this.plate = plate;
        this.hand = hand;
        this.server = server;
        this.holder = holder;
        this.held = hand == null ? ItemStack.EMPTY : inventory.player.getHeldItem(hand);
        this.up = hand == null ? 0 : CARD_Y - TABS_Y;
        IInventory cards = plate == null ? new SimpleContainer(PortPlate.CARDS) : new Group();
        IInventory modules = server ? new ItemBox(this::card, Automation.MODULES::get, CardItem.MODULES, this::cardChanged) : new SimpleContainer(CardItem.MODULES);
        IInventory sticks = server ? new ItemBox(this::card, Automation.STICKS::get, CardItem.MOST_STICKS, this::cardChanged) : new SimpleContainer(CardItem.MOST_STICKS);
        for (int i = 0; i < PortPlate.CARDS; i++) {
            addSlotToContainer(new Guarded(cards, i, LEFT + i * 20 + 1, CARD_Y + 1) {
                // A card in the hand has no plate behind these slots, so what went in would be gone when the window closes.
                @Override boolean takes(ItemStack stack) { return PlateMenu.this.hand == null && stack.getItem() instanceof CardItem; }
                @Override public boolean isEnabled() { return PlateMenu.this.hand == null; }
            });
        }
        for (int i = 0; i < CardItem.MODULES; i++) {
            addSlotToContainer(new Guarded(modules, i, LEFT + i * 20 + 1, MODULE_Y - up + 1) {
                @Override boolean takes(ItemStack stack) { return single() && hasCard() && Automation.isModule(stack) && (!FilterItem.is(stack) || filtered()); }
                @Override public boolean canTakeStack(EntityPlayer who) {
                    // Sticks on the last page would have nowhere to go.
                    if (machine() && Stacks.is(getStack(), Automation.EXTRA_FILTER_MODULE.get()))
                        for (int at = capacity() - CardItem.STICKS; at < CardItem.MOST_STICKS; at++) if (!sticks.getStackInSlot(at).isEmpty()) return false;
                    return super.canTakeStack(who);
                }
                @Override public boolean isEnabled() { return more && kind != null && (server || count == 1); }
            });
        }
        for (int i = 0; i < CardItem.MOST_STICKS; i++) {
            int at = i;
            addSlotToContainer(new Guarded(sticks, i, STICK_X + i % CardItem.STICKS * 18 + 1, STICK_Y - up + 1) {
                @Override boolean takes(ItemStack stack) { return single() && machine() && at < capacity() && RecipeStick.read(stack) != null; }
                @Override public boolean isEnabled() { return !more && kind == CardKind.MACHINE && at / CardItem.STICKS == page && (server || count == 1); }
            });
        }
        if (holder) {
            ItemStack bag = server ? CardHolder.find(player) : ItemStack.EMPTY;
            IInventory box = server ? CardHolder.box(player, bag) : new SimpleContainer(CardHolder.SLOTS);
            for (int i = 0; i < CardHolder.SLOTS; i++) {
                addSlotToContainer(new CardHolderMenu.In(box, i, HOLDER_X + i % HOLDER_WIDE * 18 + 1, HOLDER_Y - up + i / HOLDER_WIDE * 18 + 1, () -> !server || CardHolder.carries(player, bag)));
            }
        }
        playerSlots(inventory, Layout.playerX(WIDTH), PLAYER_Y - up);
    }

    /** The four cards of the chosen tab. */
    private final class Group implements Container {
        private int at(int slot) { return tab * PortPlate.CARDS + slot; }
        @Override public int getSizeInventory() { return PortPlate.CARDS; }
        @Override public boolean isEmpty() { return !plate.holds(tab); }
        @Override public ItemStack getStackInSlot(int slot) { return plate.card(at(slot)); }
        @Override public ItemStack decrStackSize(int slot, int count) { return plate.cards().decrStackSize(at(slot), count); }
        @Override public ItemStack removeStackFromSlot(int slot) { return plate.cards().removeStackFromSlot(at(slot)); }
        @Override public void setInventorySlotContents(int slot, ItemStack stack) { plate.cards().setInventorySlotContents(at(slot), stack); }
        @Override public void markDirty() { plate.cards().markDirty(); }
        @Override public boolean isUsableByPlayer(EntityPlayer player) { return true; }
        @Override public void clear() { for (int i = 0; i < PortPlate.CARDS; i++) setInventorySlotContents(i, ItemStack.EMPTY); }
    }

    /** The card whose settings are shown. */
    private ItemStack card() { return plate == null ? held : plate.card(tab * PortPlate.CARDS + selected); }
    /** Call after changing the card in place. */
    private void cardChanged() {
        if (plate != null) plate.cardsChanged();
        else player.inventory.markDirty();
    }
    /** Modules and sticks on a stack of cards would be in every one of them. */
    private boolean single() { return server ? card().getCount() == 1 : count == 1; }

    private abstract class Guarded extends Slot {
        Guarded(IInventory container, int slot, int x, int y) { super(container, slot, x, y); }
        abstract boolean takes(ItemStack stack);
        @Override public boolean isItemValid(ItemStack stack) { return mayChange() && takes(stack); }
        @Override public boolean canTakeStack(EntityPlayer who) { return mayChange(); }
        @Override public int getSlotStackLimit() { return 1; }
        @Override public int getItemStackLimit(ItemStack stack) { return 1; }
    }

    private boolean hasCard() { return server ? !card().isEmpty() : kind != null; }
    private boolean filtered() { return server ? card().getItem() instanceof CardItem c && c.kind.filtered() : kind != null && kind.filtered(); }
    /** The filter in a module slot of the card, or an empty stack. */
    public ItemStack filterIn(int module) {
        ItemStack stack = inventorySlots.get(PortPlate.CARDS + module).getStack();
        return FilterItem.is(stack) ? stack : ItemStack.EMPTY;
    }
    private boolean machine() { return server ? Stacks.is(card(), Automation.MACHINE_CARD.get()) : kind == CardKind.MACHINE; }
    /** How many samples or sticks the card has room for. */
    private int capacity() { return server ? CardItem.samples(card()) : capacity; }
    private boolean allows(Right right) { return player instanceof EntityPlayerMP p && (plate == null || plate.allows(p, right)); }
    private boolean mayChange() { return plate == null || allows(Right.MANAGE); }

    // Cards, modules and sticks, which come before the slots of a card holder.
    @Override protected boolean seats(int slot) { return slot < HOLDER_AT; }

    /** Shift-click takes things from the card holder to the plate, and puts those of the plate in the holder before anywhere else. */
    @Override public ItemStack transferStackInSlot(EntityPlayer who, int index) {
        if (!mayChange()) return ItemStack.EMPTY;
        Slot slot = inventorySlots.get(index);
        if (holder && index < HOLDER_AT + CardHolder.SLOTS && slot.getHasStack()) {
            ItemStack stack = slot.getStack(), before = stack.copy();
            if (index < HOLDER_AT ? mergeItemStack(stack, HOLDER_AT, HOLDER_AT + CardHolder.SLOTS, false) : mergeItemStack(stack, 0, HOLDER_AT, false)) {
                if (stack.isEmpty()) Menus.setByPlayer(slot, ItemStack.EMPTY, before);
                else slot.onSlotChanged();
                slot.onTake(who, stack);
                return before;
            }
        }
        return super.transferStackInSlot(who, index);
    }

    /** The card being set up stays where it is. */
    @Override public void clicked(int slot, int button, ClickType input, EntityPlayer who) {
        if (holder && CardHolderMenu.moves(this, slot, button, input, who)) return;
        if (hand != null) {
            ItemStack card = who.getHeldItem(hand);
            if (slot >= 0 && slot < inventorySlots.size() && inventorySlots.get(slot).getStack() == card) return;
            if (input == ClickType.SWAP && button >= 0 && button < who.inventory.getSizeInventory() && who.inventory.getStackInSlot(button) == card) return;
        }
        super.clicked(slot, button, input, who);
    }

    @Override public boolean canInteractWith(EntityPlayer player) {
        if (hand != null) return player.getHeldItem(hand) == held && !held.isEmpty();
        return plate == null || !plate.cable.isInvalid() && plate.cable.part(plate.side) == plate
                && Players.canInteractWithBlock(player, plate.cable.getPos(), 4);
    }

    @Override public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        if (plate != null && plate.cable.part(plate.side) == plate) plate.vanishIfBare();
    }

    /** The cables in the plate, and those that are gone but left cards behind. */
    private List<Tab> cables() {
        List<Tab> out = new ArrayList<>();
        Networks n = plate.device().networks();
        for (int g = 1; g < PortPlate.GROUPS; g++) {
            int id = plate.runOf(g);
            var run = n.graph().run(id);
            RunInfo info = n.run(id);
            if (run != null && info != null && run.type().carriesData()) {
                long far = run.a().device() == plate.device().id() ? run.b().device() : run.a().device();
                out.add(new Tab(g, run.type(), info.colour(), PortPlate.nameOf(n.device(far))));
            } else if (plate.holds(g)) {
                out.add(new Tab(g, null, -1, Component.empty()));
            }
        }
        return out;
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        ItemStack card = card();
        buf.writeVarInt(selected);
        buf.writeVarInt(tab);
        buf.writeVarInt(card.getCount());
        buf.writeUtf(plate == null ? "" : plate.device().customName());
        buf.writeByte((plate == null ? PortPlate.Light.OK : plate.light()).ordinal());
        buf.writeByte((plate == null ? Why.WORKED : plate.why(tab * PortPlate.CARDS + selected)).ordinal());
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, plate == null ? Stacks.getHoverName(card) : plate.targetName());
        List<Tab> now = plate == null ? List.of() : cables();
        buf.writeVarInt(now.size());
        for (Tab t : now) {
            buf.writeByte(t.group());
            buf.writeByte(t.type() == null ? -1 : t.type().ordinal());
            buf.writeByte(t.colour());
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, t.to());
        }
        boolean has = card.getItem() instanceof CardItem;
        buf.writeBoolean(has);
        if (!has) return;
        CardSettings s = CardItem.settings(card);
        buf.writeByte(((CardItem) card.getItem()).kind.ordinal());
        buf.writeByte(s.mode().ordinal());
        buf.writeBoolean(s.deny());
        buf.writeBoolean(s.kindOnly());
        buf.writeVarLong(s.amount());
        buf.writeInt(s.priority());
        buf.writeByte(s.side().map(EnumFacing::ordinal).orElse(-1));
        buf.writeByte(s.redstone().ordinal());
        buf.writeByte(s.vlan());
        buf.writeByte(s.order().ordinal());
        buf.writeByte(s.take());
        buf.writeUtf(s.maker());
        buf.writeByte(plate == null ? -1 : plate.direction().getOpposite().ordinal());
        MachineSetup m = s.machine();
        buf.writeBoolean(m.push());
        buf.writeByte(m.pull().ordinal());
        buf.writeByte(m.blocking().ordinal());
        for (EnumFacing d : EnumFacing.values()) buf.writeByte(m.use(d, s.side()).ordinal());
        buf.writeVarInt(CardItem.samples(card));
        Keys keys = Keys.in(Entities.registryAccess(player));
        buf.writeVarInt(s.filter().size());
        for (ResKey key : s.filter()) GameCodecs.STACK_STREAM.encode(buf, keys.shown(key));
    }

    @Override public void read(RegistryFriendlyByteBuf buf) {
        selected = buf.readVarInt();
        tab = buf.readVarInt();
        count = buf.readVarInt();
        name = buf.readUtf();
        light = PortPlate.Light.values()[buf.readByte()];
        why = Why.values()[buf.readByte()];
        target = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
        List<Tab> cables = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) {
            int group = buf.readByte(), type = buf.readByte(), colour = buf.readByte();
            cables.add(new Tab(group, type < 0 ? null : CableType.values()[type], colour, ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf)));
        }
        tabs = cables;
        if (!buf.readBoolean()) {
            kind = null;
            settings = CardSettings.DEFAULT;
            filter = List.of();
            capacity = CardSettings.SAMPLES;
            return;
        }
        kind = CardKind.values()[buf.readByte()];
        Mode mode = Mode.values()[buf.readByte()];
        boolean deny = buf.readBoolean(), kindOnly = buf.readBoolean();
        long amount = buf.readVarLong();
        int priority = buf.readInt(), side = buf.readByte(), redstone = buf.readByte(), vlan = buf.readByte(), order = buf.readByte(), take = buf.readByte();
        String maker = buf.readUtf();
        int lies = buf.readByte();
        own = lies < 0 ? null : EnumFacing.values()[lies];
        boolean push = buf.readBoolean();
        MachineSetup.Pull pull = MachineSetup.Pull.values()[buf.readByte()];
        MachineSetup.Blocking blocking = MachineSetup.Blocking.values()[buf.readByte()];
        List<MachineSetup.Use> uses = new ArrayList<>();
        for (int i = 0; i < EnumFacing.values().length; i++) uses.add(MachineSetup.Use.values()[buf.readByte()]);
        settings = new CardSettings(mode, List.of(), deny, kindOnly, amount, priority,
                side < 0 ? Optional.empty() : Optional.of(EnumFacing.values()[side]), CardSettings.Redstone.values()[redstone], vlan, maker, new MachineSetup(uses, push, pull, blocking), CardSettings.Order.values()[order], take);
        capacity = buf.readVarInt();
        List<ItemStack> shown = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) shown.add(GameCodecs.STACK_STREAM.decode(buf));
        filter = shown;
    }

    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {
        if (action == SELECT) {
            int slot = buf.readVarInt();
            if (slot >= 0 && slot < PortPlate.CARDS && allows(Right.VIEW)) selected = slot;
            syncSoon();
            return;
        }
        if (action == TAB) {
            int group = buf.readVarInt();
            if (plate == null || group < 0 || group >= PortPlate.GROUPS || !allows(Right.VIEW)) return;
            tab = group;
            selected = 0;
            for (int i = PortPlate.CARDS - 1; i >= 0; i--) if (!plate.card(group * PortPlate.CARDS + i).isEmpty()) selected = i;
            syncSoon();
            return;
        }
        if (action == NAME) {
            String to = Task.host(buf.readUtf(32));
            if (plate != null && allows(Right.MANAGE) && !to.equals(plate.device().customName())) plate.device().rename(to);
            syncSoon();
            return;
        }
        if (action == SET_FILTER) {
            int module = buf.readVarInt();
            if (module >= 0 && module < CardItem.MODULES && allows(Right.VIEW)) setFilter(player, module);
            return;
        }
        ItemStack card = card();
        if (!allows(Right.MANAGE) || !(card.getItem() instanceof CardItem item)) return;
        CardSettings s = CardItem.settings(card);
        CardSettings next = switch (action) {
            case MODE -> {
                int mode = buf.readVarInt();
                yield mode >= 0 && mode < Mode.values().length && item.kind.modes().contains(Mode.values()[mode]) ? s.withMode(Mode.values()[mode]) : s;
            }
            case DENY -> s.withDeny(!s.deny());
            case KIND_ONLY -> s.withKindOnly(!s.kindOnly());
            case AMOUNT -> s.withAmount(buf.readVarLong());
            case PRIORITY -> s.withPriority(buf.readInt());
            case SIDE -> {
                int side = buf.readByte();
                yield s.withSide(side < 0 || side >= EnumFacing.values().length ? Optional.empty() : Optional.of(EnumFacing.values()[side]));
            }
            case REDSTONE -> {
                int rule = buf.readVarInt();
                yield rule >= 0 && rule < CardSettings.Redstone.values().length ? s.withRedstone(CardSettings.Redstone.values()[rule]) : s;
            }
            case VLAN -> s.withVlan(buf.readVarInt());
            case FILTER -> filtered(card, item.kind, s, buf.readVarInt(), getCarried());
            case SAMPLE -> {
                int index = buf.readVarInt();
                ItemStack sent = GameCodecs.STACK_STREAM.decode(buf);
                // Something dragged onto a slot never takes a sample out.
                yield sent.isEmpty() ? s : filtered(card, item.kind, s, index, sent);
            }
            case BLOCKING -> s.withMachine(s.machine().nextBlocking());
            case PUSH -> s.withMachine(s.machine().withPush(!s.machine().push()));
            case PULL -> s.withMachine(s.machine().nextPull());
            case USE -> {
                int side = buf.readByte();
                yield side < 0 || side >= EnumFacing.values().length ? s : s.withMachine(s.machine().next(EnumFacing.values()[side], s.side()));
            }
            case ORDER -> s.withOrder(CardSettings.Order.values()[(s.order().ordinal() + 1) % CardSettings.Order.values().length]);
            case TAKE -> s.withTake(buf.readInt());
            case MAKER -> s.withMaker(buf.readUtf(32));
            default -> s;
        };
        if (next.equals(s)) return;
        CardItem.set(card, next);
        cardChanged();
        syncSoon();
    }

    /** Opens the filter in a module slot of the card. Its way back leads to this card again. */
    private void setFilter(EntityPlayerMP player, int module) {
        ItemStack card = card(), filter = filterIn(module);
        int tab = this.tab, slot = selected;
        if (filter.isEmpty() || card.getCount() != 1) return;
        // While the card lies where it was. Another card in its place has filters of its own.
        ItemBox modules = new ItemBox(() -> !card.isEmpty() && (plate == null || plate.card(tab * PortPlate.CARDS + slot) == card) ? card : ItemStack.EMPTY, Automation.MODULES::get, CardItem.MODULES, this::cardChanged);
        FilterMenu.open(player, new FilterMenu.Source(() -> modules.getStackInSlot(module), modules::markDirty,
                p -> canInteractWith(p) && Stacks.is(modules.getStackInSlot(module), filter.getItem()), p -> mayChange(), p -> {
                    if (!allows(Right.VIEW)) return;
                    Platform.GET.openMenu(p, new SimpleMenuProvider((id, inventory, who) -> {
                        PlateMenu again = new PlateMenu(id, inventory, plate, hand, true, !CardHolder.find(who).isEmpty());
                        again.tab = tab;
                        again.selected = slot;
                        return again;
                    }, plate == null ? Stacks.getHoverName(card) : plate.title()), buf -> open(buf, hand, p));
                }));
    }

    /** What a filter slot is given becomes the sample. An empty stack, as from a click with an empty hand, takes the sample out. */
    private CardSettings filtered(ItemStack card, CardKind kind, CardSettings s, int index, ItemStack given) {
        if (!kind.filtered() || index < 0 || index >= CardItem.samples(card)) return s;
        List<ResKey> samples = new ArrayList<>(s.filter());
        if (given.isEmpty()) {
            if (index < samples.size()) samples.remove(index);
        } else {
            ResKey key = kind == CardKind.ITEM ? null : Platform.GET.fluidIn(Entities.registryAccess(player), given);
            if (kind == CardKind.WORLD && key != null && key.kind() == ResKey.Kind.GAS) key = null;
            // For a world card a bucket stands for what is in it, unless it clicks with it.
            if (kind == CardKind.ITEM || kind == CardKind.WORLD && (key == null || s.mode() == Mode.USE)) key = Keys.in(Entities.registryAccess(player)).of(given);
            if (key == null || samples.contains(key)) return s;
            if (index < samples.size()) samples.set(index, key);
            else samples.add(key);
        }
        return s.withFilter(samples);
    }
}
