package dev.siliconics.automation;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.ByteBufCodecs;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.Kind;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.mc.SimpleMenuProvider;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.StreamCodec;
import dev.siliconics.mc.TagKey;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import org.jspecify.annotations.Nullable;

/** Sets up a filter in a hand or in a card. Samples are copies, so nothing is used up. */
public final class FilterMenu extends SyncedMenu {
    public static final int DENY = 0, KIND_ONLY = 1, NOT = 2, REMOVE = 3, ADD = 4, ADD_EXAMPLE = 5, BACK = 6, SAMPLE = 7;

    /** The window of a list filter from the top: the samples, the two rules, the inventory. */
    public static final int LIST_WIDTH = 176, LIST_RULE_Y = Layout.TOP + Filter.SAMPLES / 9 * Layout.SLOT + Layout.GAP;
    /** That of an advanced filter: the example and what is typed, the lines, and then the rule left of the inventory, so that it fits a small screen. */
    public static final int LINES_WIDTH = 258, ROWS = 6, ROW = 16, ADD_Y = Layout.TOP, LINES_Y = ADD_Y + Layout.SLOT + Layout.GAP, LINES_H = ROWS * ROW + 4, LINES_RULE_Y = LINES_Y + LINES_H + Layout.GAP;

    private static final StreamCodec<RegistryFriendlyByteBuf, Filter> STREAM = ByteBufCodecs.fromCodecWithRegistries(Filter.CODEC);

    /**
     * Where the filter lies.
     *
     * @param stack   the filter, or an empty stack once it is gone
     * @param changed called after it was written on
     * @param valid   whether the player can still reach it
     * @param may     whether the player may change it
     * @param back    opens the screen it was reached from, or null
     */
    record Source(Supplier<ItemStack> stack, Runnable changed, Predicate<EntityPlayer> valid, Predicate<EntityPlayer> may, @Nullable Consumer<EntityPlayerMP> back) {
        static Source hand(EntityPlayerMP player, EnumHand hand) {
            ItemStack held = player.getHeldItem(hand);
            return new Source(() -> held, () -> player.inventory.markDirty(), p -> p.getHeldItem(hand) == held && !held.isEmpty(), p -> true, null);
        }
    }

    static void open(EntityPlayerMP player, Source source) {
        ItemStack filter = source.stack.get();
        if (!(filter.getItem() instanceof FilterItem item)) return;
        Platform.GET.openMenu(player, new SimpleMenuProvider((id, inventory, who) -> new FilterMenu(id, inventory, source, item.advanced), Stacks.getHoverName(filter)),
                buf -> { buf.writeBoolean(item.advanced); buf.writeBoolean(source.back != null); });
    }

    public final boolean advanced;
    /** Whether there is a screen to go back to. */
    public final boolean returns;
    private final @Nullable Source source;
    /** The samples of a list filter, or the one example of an advanced filter. */
    private final SimpleContainer shown;
    public Filter filter = Filter.EMPTY;

    /** The client's copy. */
    public FilterMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) { this(id, inventory, null, extra.readBoolean(), extra.readBoolean()); }
    private FilterMenu(int id, InventoryPlayer inventory, Source source, boolean advanced) { this(id, inventory, source, advanced, source.back != null); }

    private FilterMenu(int id, InventoryPlayer inventory, @Nullable Source source, boolean advanced, boolean returns) {
        super(Automation.FILTER_MENU.get(), id, inventory);
        this.source = source;
        this.advanced = advanced;
        this.returns = returns;
        shown = new SimpleContainer(advanced ? 1 : Filter.SAMPLES);
        for (int i = 0; i < shown.getSizeInventory(); i++) {
            addSlotToContainer(new Slot(shown, i, Layout.MARGIN + i % 9 * Layout.SLOT + 1, Layout.TOP + i / 9 * Layout.SLOT + 1) {
                @Override public boolean isItemValid(ItemStack stack) { return false; }
                @Override public boolean canTakeStack(EntityPlayer player) { return false; }
            });
        }
        playerSlots(inventory, advanced ? width() - Layout.MARGIN - Layout.NINE + 1 : Layout.playerX(width()), playerY());
        if (source == null) return;
        filter = Filter.of(source.stack.get());
        showSamples();
    }

    public int width() { return advanced ? LINES_WIDTH : LIST_WIDTH; }
    public int playerY() { return advanced ? LINES_RULE_Y + 1 : Layout.playerY(LIST_RULE_Y + Layout.BUTTON); }

    /** The example of an advanced filter, whose names the player chooses from. */
    public ItemStack example() { return advanced ? shown.getStackInSlot(0) : ItemStack.EMPTY; }

    private void showSamples() {
        if (advanced) return;
        Keys keys = Keys.in(Entities.registryAccess(player));
        for (int i = 0; i < Filter.SAMPLES; i++) {
            List<ResKey> of = i < filter.lines().size() ? filter.lines().get(i).keys() : List.of();
            shown.setInventorySlotContents(i, of.isEmpty() ? ItemStack.EMPTY : keys.shown(of.getFirst()));
        }
    }

    /** Takes up what another player changed in a window of their own on the same filter. */
    private void fresh() {
        if (source == null || !FilterItem.is(source.stack.get())) return;
        Filter now = Filter.of(source.stack.get());
        if (now.equals(filter)) return;
        filter = now;
        showSamples();
        syncSoon();
    }
    @Override public void detectAndSendChanges() {
        fresh();
        super.detectAndSendChanges();
    }

    private void change(Filter to) {
        ItemStack stack = source.stack.get();
        if (to.equals(filter) || !source.may.test(player) || !FilterItem.is(stack)) return;
        filter = to;
        to.write(stack);
        source.changed.run();
        showSamples();
        syncSoon();
    }

    // ------------------------------------------------------------------ samples
    @Override public void clicked(int slot, int button, ClickType input, EntityPlayer who) {
        if (slot >= 0 && slot < shown.getSizeInventory()) {
            if (source == null || input != ClickType.PICKUP && input != ClickType.QUICK_MOVE || !canInteractWith(who)) return;
            ItemStack held = input == ClickType.PICKUP ? getCarried() : ItemStack.EMPTY;
            give(slot, held);
            return;
        }
        // The filter being set up stays where it is.
        ItemStack mine = source == null ? ItemStack.EMPTY : source.stack.get();
        if (!mine.isEmpty()) {
            if (slot >= 0 && slot < inventorySlots.size() && inventorySlots.get(slot).getStack() == mine) return;
            if (input == ClickType.SWAP && button >= 0 && button < who.inventory.getSizeInventory() && who.inventory.getStackInSlot(button) == mine) return;
        }
        super.clicked(slot, button, input, who);
    }

    /** What a filter slot does with what it is given. */
    private void give(int slot, ItemStack held) {
        if (advanced) shown.setInventorySlotContents(0, held.isEmpty() ? ItemStack.EMPTY : Stacks.copyWithCount(held, 1));
        else sample(slot, held);
    }

    /** With something held it becomes the sample, with an empty hand the sample goes. */
    private void sample(int slot, ItemStack held) {
        fresh();
        List<Filter.Line> lines = new ArrayList<>(filter.lines());
        if (held.isEmpty()) {
            if (slot >= lines.size()) return;
            lines.remove(slot);
        } else {
            Filter.Line line = line(held);
            if (line == null || lines.stream().anyMatch(line::same)) return;
            if (slot < lines.size()) lines.set(slot, line);
            else if (lines.size() < Filter.SAMPLES) lines.add(line);
            else return;
        }
        change(filter.withLines(lines));
    }
    /** An item, with the fluid it holds if it holds one. */
    private Filter.@Nullable Line line(ItemStack stack) {
        ResKey item = Keys.in(Entities.registryAccess(player)).of(stack), fluid = Platform.GET.fluidIn(Entities.registryAccess(player), stack);
        return item == null ? null : fluid == null ? Filter.Line.of(item) : Filter.Line.of(item, fluid);
    }

    /** Shift-click makes an item of the inventory a sample. */
    @Override public ItemStack transferStackInSlot(EntityPlayer who, int index) {
        ItemStack stack = inventorySlots.get(index).getStack();
        if (source == null || stack.isEmpty()) return ItemStack.EMPTY;
        if (advanced) shown.setInventorySlotContents(0, Stacks.copyWithCount(stack, 1));
        else sample(Filter.SAMPLES, stack);
        return ItemStack.EMPTY;
    }

    @Override public boolean canInteractWith(EntityPlayer who) { return source == null || source.valid.test(who); }

    // ------------------------------------------------------------------ the screen
    @Override protected void write(RegistryFriendlyByteBuf buf) { STREAM.encode(buf, filter); }
    @Override public void read(RegistryFriendlyByteBuf buf) { filter = STREAM.decode(buf); }

    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {
        fresh();
        List<Filter.Line> lines = new ArrayList<>(filter.lines());
        switch (action) {
            case BACK -> { if (source.back != null) source.back.accept(player); }
            case DENY -> { if (!advanced) change(filter.withDeny(!filter.deny())); }
            case KIND_ONLY -> change(filter.withKindOnly(!filter.kindOnly()));
            case NOT, REMOVE -> {
                int at = buf.readVarInt();
                if (!advanced || at < 0 || at >= lines.size()) return;
                if (action == NOT) lines.set(at, lines.get(at).turned());
                else lines.remove(at);
                change(filter.withLines(lines));
            }
            case ADD -> add(lines, read(buf.readUtf(Filter.LONGEST)));
            case ADD_EXAMPLE -> {
                ResKey key = Keys.in(Entities.registryAccess(player)).of(example());
                add(lines, key == null ? null : Filter.Line.of(key));
            }
            case SAMPLE -> {
                int slot = buf.readVarInt();
                ItemStack sent = GameCodecs.STACK_STREAM.decode(buf);
                // Something dragged onto a slot never takes a sample out.
                if (slot >= 0 && slot < shown.getSizeInventory() && !sent.isEmpty()) give(slot, sent);
            }
            default -> {}
        }
    }
    private void add(List<Filter.Line> lines, Filter.@Nullable Line line) {
        if (!advanced || line == null || lines.size() >= Filter.LINES || lines.stream().anyMatch(line::same)) return;
        lines.add(line);
        change(filter.withLines(lines));
    }

    /** The line for what a player wrote: a tag, a mod, or the id of an item, fluid or chemical. One id may name both a fluid and a chemical. Null if this game has no such thing. */
    public static Filter.@Nullable Line read(String text) {
        String name = text.strip();
        if (name.startsWith("@")) return mod(name.substring(1)) ? Filter.Line.of(name) : null;
        boolean tag = name.startsWith("#");
        // As in a task, a group without an owner is one of the ore dictionary.
        ResourceLocation id = Ids.tryParse(tag ? (name.contains(":") ? "" : "c:") + name.substring(1) : name);
        if (id == null) return null;
        if (tag) {
            boolean known = BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, id)).isPresent() || BuiltInRegistries.FLUID.getTag(TagKey.create(Registries.FLUID, id)).isPresent();
            return known ? Filter.Line.of("#" + id) : null;
        }
        if (!Kind.of(id).isEmpty()) return Filter.Line.of(ResKey.item(Kind.of(id).id().toString()));
        List<ResKey> named = new ArrayList<>();
        if (BuiltInRegistries.FLUID.containsKey(id) && !id.equals(BuiltInRegistries.FLUID.getDefaultKey())) named.add(ResKey.fluid(id.toString()));
        if (Keys.chemical(ResKey.gas(id.toString()))) named.add(ResKey.gas(id.toString()));
        return named.isEmpty() ? null : Filter.Line.of(named.toArray(ResKey[]::new));
    }
    private static boolean mod(String name) {
        return BuiltInRegistries.ITEM.keySet().stream().anyMatch(id -> id.getNamespace().equals(name)) || BuiltInRegistries.FLUID.keySet().stream().anyMatch(id -> id.getNamespace().equals(name));
    }
}
