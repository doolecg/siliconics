package dev.siliconics.terminal;

import dev.siliconics.Hooks;
import dev.siliconics.Keys;
import dev.siliconics.Packets;
import dev.siliconics.UnknownItem;
import dev.siliconics.automation.CardSettings;
import dev.siliconics.automation.PortPlate;
import dev.siliconics.automation.RecipeFiles;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Job;
import dev.siliconics.core.craft.Plan;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.core.security.Right;
import dev.siliconics.core.storage.StorageIndex;
import dev.siliconics.core.terminal.Listing;
import dev.siliconics.core.terminal.Mirror;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ComponentSerialization;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.Entities;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.ItemContainerContents;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.mc.Stacks;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.Mount;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.platform.Platform;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The screen of any terminal. The server owns every rule: the client names an entry by the number it was sent, and each
 * action checks the right it needs.
 */
public final class TerminalMenu extends SyncedMenu {
    /** Sends one packet of the item list. */
    public interface Sender { void send(EntityPlayerMP to, byte[] data); }

    public static final int CLICK = 0, ASK = 1, START = 2, SHOW_JOBS = 3, CANCEL_JOB = 4, WRITE_STICK = 5,
            CLEAR_NETWORK = 6, CLEAR_INVENTORY = 7, MODE = 8, MAKER = 9, CANCEL_PLAN = 10, FILL = 11, FILL_PROCESSING = 12,
            FILE = 13, CLEAR_DRAFT = 14, TO = 15, SHOW_FILES = 16, OPEN_FILE = 17, DELETE_FILE = 18, WHERE = 19;

    /** Where some of an entry is stored, and how much. */
    public record Place(Component name, long count) {}

    private static final int CARDS = TerminalAccess.CARDS, GRID = TerminalAccess.GRID, OUTPUTS = Draft.OUTPUTS;
    private static final int FIRST_GRID = CARDS;
    public static final int RESULT = FIRST_GRID + GRID, STICK = RESULT + 1, GHOST_INPUT = STICK + 1, GHOST_OUTPUT = GHOST_INPUT + GRID;
    private static final int GHOST_END = GHOST_OUTPUT + OUTPUTS;
    public static final int WRITTEN = GHOST_END;

    public static final int COLUMNS = 10, LEFT = Layout.MARGIN, BAR = LEFT + COLUMNS * Layout.SLOT + Layout.GAP, BAR_WIDE = 12, WIDTH = BAR + BAR_WIDE + Layout.MARGIN,
            GRID_TOP = Layout.TOP + Layout.BUTTON + Layout.GAP;
    /** Beside the nine slots of a recipe, from the left: two buttons, what it makes, and the sticks. The view cards stand at the right edge. */
    public static final int CLEAR_X = LEFT + 3 * Layout.SLOT + Layout.GAP, MADE_X = CLEAR_X + Layout.ICON + Layout.GAP, STICKS_X = MADE_X + Layout.SLOT + Layout.GAP, CARDS_X = WIDTH - Layout.MARGIN - Layout.SLOT;
    private static final int PACKET_BYTES = 30_000, SEND_EVERY = 4, CRAFTABLE_EVERY = 20;

    /** The menu slot of a cell of the crafting grid, 0 to 8. */
    public static int gridSlot(int cell) { return FIRST_GRID + cell; }

    /** Rows of the item grid. The client sets this from its config; the server does not care where slots are drawn. */
    public static ToIntFunction<TerminalKind> visibleRows = kind -> 6;

    public final TerminalKind kind;
    private final @Nullable TerminalAccess access;
    private final Sender sender;
    private final InventoryPlayer inventory;
    private int rows;

    private final IInventory cards, grid;
    private final SimpleContainer result = new SimpleContainer(1);
    private final Draft draft;
    private final SimpleContainer ghosts;

    // Seen by both sides.
    private boolean planning, planFailed, stockChanged, mayCraft;
    /** The name the file gets if the player gives none. */
    private String suggested = "";
    /** What came of the last try to write a file, and the name it has. */
    private String note = "", saved = "";
    private List<FileRow> files = List.of();
    private int placesOf = -1;
    private List<Place> places = List.of();
    /** Why there is nothing to show: the end of a text's name, or empty. */
    private String down = "";
    private TerminalStatus status = TerminalStatus.OFF;
    private @Nullable PlanView planView;
    private List<Jobs.Row> jobRows = List.of();
    /** Client side: the item list as last received. */
    public final Mirror mirror = new Mirror();

    // Server side only.
    private @Nullable Network watched;
    private Listing listing = new Listing();
    private Predicate<ResKey> shown = key -> true;
    private final Consumer<StorageIndex.Changes> watcher = changes -> changes.counts().forEach(this::count);
    private List<ItemStack> seenCards = List.of(), seenGrid = List.of();
    /** The written stick as last seen. A different one that the player puts in is opened. */
    private ItemStack seenStick;
    private boolean closed, showJobs, showFiles;
    private int age;
    private @Nullable CompletableFuture<Plan> pending;
    private @Nullable Plan plan;
    private @Nullable ResKey asked;
    private long askedAmount;

    public TerminalMenu(int id, InventoryPlayer inventory, TerminalAccess access, Sender sender) {
        this(id, inventory, access, access.screen(), sender);
    }

    public TerminalMenu(int id, InventoryPlayer inventory, TerminalAccess access) {
        this(id, inventory, access, access.screen(), null);
    }

    /** The client's copy. */
    TerminalMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf buf) { this(id, inventory, null, buf.readEnum(TerminalKind.class), null); }

    private TerminalMenu(int id, InventoryPlayer inventory, @Nullable TerminalAccess access, TerminalKind kind, @Nullable Sender sender) {
        super(Terminals.MENU.get(), id, inventory);
        this.inventory = inventory;
        this.access = access;
        this.kind = kind;
        this.sender = sender != null ? sender : (to, data) -> Packets.send(to, "terminal", buf -> { buf.writeVarInt(windowId); buf.writeBytes(data); });
        cards = access != null ? access.cards() : new SimpleContainer(CARDS);
        grid = access != null && access.grid() != null ? access.grid() : new SimpleContainer(TerminalAccess.CRAFTING_SLOTS);
        draft = access != null && access.draft() != null ? access.draft() : new Draft(() -> {});
        ghosts = draft.samples;
        seenStick = grid.getStackInSlot(TerminalAccess.WRITTEN).copy();
        rows = visibleRows.applyAsInt(kind);
        for (Slot s : layout()) addSlotToContainer(s);
        playerSlots(inventory, Layout.playerX(WIDTH), inventoryTop());
    }

    // ------------------------------------------------------------------ layout
    /** Top of the part below the item grid. */
    public int bottom() { return GRID_TOP + rows * Layout.SLOT + Layout.GAP; }
    public int inventoryTop() { return Layout.playerY(bottom() + kind.height); }
    public int height() { return Layout.height(inventoryTop()); }
    public int rows() { return rows; }

    private List<Slot> layout() {
        List<Slot> out = new ArrayList<>();
        int b = bottom();
        for (int i = 0; i < CARDS; i++) {
            out.add(new Stored(cards, i, kind == TerminalKind.PLAIN ? LEFT + 1 + i * 18 : CARDS_X + 1, kind == TerminalKind.PLAIN ? b + 1 : b + 1 + i * 18) {
                @Override public boolean isItemValid(ItemStack stack) { return ViewFilterCard.fits(stack) && super.isItemValid(stack); }
                @Override public int getSlotStackLimit() { return 1; }
            });
        }
        if (kind == TerminalKind.PLAIN) return out;
        for (int i = 0; i < GRID; i++) {
            out.add(new Stored(grid, i, LEFT + 1 + i % 3 * 18, b + 1 + i / 3 * 18) {
                @Override public boolean isEnabled() { return crafting(); }
            });
        }
        out.add(new Shown(result, 0, MADE_X + 1, b + 19, () -> crafting() || !draft.processing()));
        out.add(new Stored(grid, TerminalAccess.STICK, STICKS_X + 1, b + 1) {
            @Override public boolean isItemValid(ItemStack stack) { return blank(stack) && super.isItemValid(stack); }
            @Override public boolean isEnabled() { return pattern(); }
        });
        for (int i = 0; i < GRID; i++) out.add(new Shown(ghosts, i, LEFT + 1 + i % 3 * 18, b + 1 + i / 3 * 18, this::pattern));
        for (int i = 0; i < OUTPUTS; i++) out.add(new Shown(ghosts, GRID + i, MADE_X + 1, b + 1 + i * 18, () -> pattern() && draft.processing()));
        out.add(new Stored(grid, TerminalAccess.WRITTEN, CARDS_X - Layout.GAP - Layout.SLOT + 1, b + 1) {
            @Override public boolean isItemValid(ItemStack stack) { return RecipeStick.read(stack) != null && super.isItemValid(stack); }
            @Override public int getSlotStackLimit() { return 1; }
            @Override public int getItemStackLimit(ItemStack stack) { return 1; }
            @Override public boolean isEnabled() { return pattern(); }
        });
        return out;
    }

    private boolean crafting() { return kind == TerminalKind.CRAFTING; }
    private boolean pattern() { return kind == TerminalKind.PATTERN; }
    private static boolean blank(ItemStack stack) { return Stacks.is(stack, RecipeStick.ITEM.get()) && RecipeStick.read(stack) == null; }

    /** Client side: moves every slot to suit a grid of this many rows. The screen is then made again. */
    public void relayout(int rows) {
        this.rows = rows;
        List<Slot> fresh = layout();
        int top = inventoryTop(), left = Layout.playerX(WIDTH);
        for (int i = 0; i < 36; i++) {
            fresh.add(i < 27 ? new Slot(inventory, 9 + i, left + i % 9 * 18, top + i / 9 * 18)
                    : new Slot(inventory, i - 27, left + (i - 27) * 18, top + 58));
        }
        for (int i = 0; i < fresh.size(); i++) {
            fresh.get(i).slotNumber = i;
            inventorySlots.set(i, fresh.get(i));
        }
    }

    /** A slot that keeps what is put in it, with the rights of the network in front. */
    private class Stored extends Slot {
        Stored(IInventory container, int slot, int x, int y) { super(container, slot, x, y); }
        /** Without this a dedicated server would not have it, as the game asks for it on a client only. */
        @Override public boolean isEnabled() { return true; }
        @Override public boolean isItemValid(ItemStack stack) { return isEnabled() && permits(Right.INSERT) && (access == null || access.accepts(stack)); }
        @Override public boolean canTakeStack(EntityPlayer player) { return isEnabled() && permits(Right.TAKE); }
    }

    /** A slot that only shows something. Clicks on it are handled by the menu. */
    /** Whether a slot holds a sample of the recipe being written. */
    public boolean isSample(Slot slot) { return slot instanceof Shown shown && slot.inventory == ghosts && shown.isEnabled(); }

    private class Shown extends Slot {
        private final BooleanSupplier active;
        Shown(IInventory container, int slot, int x, int y, BooleanSupplier active) {
            super(container, slot, x, y);
            this.active = active;
        }
        @Override public boolean isItemValid(ItemStack stack) { return false; }
        @Override public boolean canTakeStack(EntityPlayer player) { return false; }
        @Override public boolean isEnabled() { return active.getAsBoolean(); }
    }

    // ------------------------------------------------------------------ rights
    /** The network to show, or null while there is none or nothing on it can run a terminal. */
    private @Nullable Network network() {
        Network n = access == null ? null : access.network();
        return n == null || Terminals.NEEDS_COMPUTER.get() && !n.hasComputer() ? null : n;
    }

    private boolean allows(Right right) {
        NetDevice d = access == null ? null : access.device();
        return d != null && player instanceof EntityPlayerMP p && d.networks().allows(p, d.id(), right);
    }

    /** The client does not know its rights, so it lets the server correct it. */
    private boolean permits(Right right) { return access == null || allows(right); }

    @Override public boolean canInteractWith(EntityPlayer player) { return access == null || access.stillValid(player) && allows(Right.VIEW); }

    // ------------------------------------------------------------------ the list
    private void count(ResKey key, long amount) {
        if (shown.test(key)) listing.count(key, amount);
    }

    @Override public void detectAndSendChanges() {
        if (!closed && player instanceof EntityPlayerMP to && access != null) tick(to);
        super.detectAndSendChanges();
    }

    private void tick(EntityPlayerMP to) {
        Network n = allows(Right.VIEW) ? network() : null;
        List<ItemStack> now = copies(cards, 0, CARDS);
        boolean reset = false;
        if (n != watched || !same(now, seenCards)) {
            if (watched != null) watched.unwatch(watcher);
            watched = n;
            seenCards = now;
            shown = ViewFilterCard.filter(now).and(key -> !RecipeFiles.is(key));
            listing = new Listing(listing.next());
            if (n != null) {
                n.watch(watcher);
                n.index().each(this::count);
                craftable(n);
            }
            reset = true;
            age = 0;
        } else if (n != null && age % CRAFTABLE_EVERY == 0) {
            craftable(n);
        }
        if (age++ % SEND_EVERY == 0) send(to, reset);
        if (pattern()) openStick();
        if (kind != TerminalKind.PLAIN) preview(to);
        finishPlanning(to);
        status = TerminalStatus.of(n);
        down = n != null ? "" : access.network() == null ? "no_network" : "no_computer";
        mayCraft = allows(Right.CRAFT);
        planning = pending != null;
        planView = n == null || plan == null ? null : PlanView.of(plan, n);
        files = showFiles && n != null ? FileRow.of(n) : List.of();
        ResKey held = n == null || placesOf < 0 ? null : listing.key(placesOf);
        if (age % SEND_EVERY == 0) places = held == null ? List.of() : places(n, held);
        jobRows = showJobs ? Jobs.rows(n) : List.of();
    }

    private void craftable(Network n) {
        Set<ResKey> keys = new HashSet<>(n.networks.craft().craftable(n));
        keys.removeIf(shown.negate());
        listing.craftable(keys);
    }

    private void send(EntityPlayerMP to, boolean reset) {
        while (reset || listing.pending()) {
            List<Listing.Line> lines = listing.take(PACKET_BYTES);
            if (lines.isEmpty() && !reset) return;
            boolean first = reset;
            sender.send(to, Packets.pack(Entities.registryAccess(to), buf -> TerminalWire.write(buf, first, lines)));
            reset = false;
        }
    }

    @Override public void onContainerClosed(EntityPlayer player) {
        super.onContainerClosed(player);
        closed = true;
        if (watched != null) watched.unwatch(watcher);
        watched = null;
        if (pending != null) pending.cancel(false);
    }

    private static List<ItemStack> copies(IInventory from, int first, int count) {
        List<ItemStack> out = new ArrayList<>(count);
        for (int i = first; i < first + count; i++) out.add(from.getStackInSlot(i).copy());
        return out;
    }

    private static boolean same(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.areItemStacksEqual(a.get(i), b.get(i))) return false;
        return true;
    }

    // ------------------------------------------------------------------ clicks
    @Override public void clicked(int slot, int button, ClickType input, EntityPlayer player) {
        if (access != null && movesOpener(slot, button, input)) return;
        if (kind == TerminalKind.PLAIN || slot != RESULT && (slot < GHOST_INPUT || slot >= GHOST_END)) {
            super.clicked(slot, button, input, player);
        } else if (player instanceof EntityPlayerMP p && canInteractWith(p)) {
            if (slot == RESULT) craft(p, input);
            else if (pattern()) ghost(slot - GHOST_INPUT, button, input);
        }
    }

    /** Whether a click would move the item the screen works from, as a hand-held terminal does. */
    private boolean movesOpener(int slot, int button, ClickType input) {
        if (slot >= 0 && slot < inventorySlots.size() && access.isOpener(inventorySlots.get(slot).getStack())) return true;
        return input == ClickType.SWAP && button >= 0 && button < inventory.getSizeInventory() && access.isOpener(inventory.getStackInSlot(button));
    }

    @Override public boolean canDragIntoSlot(Slot slot) { return !(slot instanceof Shown); }
    @Override public boolean canMergeSlot(ItemStack carried, Slot slot) { return !(slot instanceof Shown); }

    /**
     * Sets a sample. In a processing recipe, a right click with a filled container sets its fluid rather than the container,
     * and a sneaking right click on an input marks it as coming back after every run.
     */
    private void ghost(int index, int button, ClickType input) {
        if (!allows(Right.CRAFT) || index >= GRID && !draft.processing()) return;
        if (input == ClickType.QUICK_MOVE) {
            ItemStack there = ghosts.getStackInSlot(index);
            if (button == 1 && draft.processing() && index < GRID && !there.isEmpty()) {
                ItemStack marked = there.copy();
                Ghost.set(marked, Ghost.of(there).kept(!Ghost.of(there).kept()));
                ghosts.setInventorySlotContents(index, marked);
            } else {
                ghosts.setInventorySlotContents(index, ItemStack.EMPTY);
            }
        } else if (input == ClickType.PICKUP) {
            ItemStack held = getCarried();
            var fluid = button == 1 && draft.processing() && !held.isEmpty() ? Platform.GET.drain(Stacks.copyWithCount(held, 1)) : null;
            ResKey key = fluid == null ? null : Keys.in(Entities.registryAccess(player)).of(fluid.fluid(), fluid.patch());
            if (key != null) {
                ghosts.setInventorySlotContents(index, fluidSample(key, fluid.amount()));
                return;
            }
            var chemical = button == 1 && draft.processing() ? Platform.GET.chemicals().in(held) : null;
            if (chemical != null) {
                ghosts.setInventorySlotContents(index, fluidSample(chemical.key(), chemical.amount()));
                return;
            }
            ghosts.setInventorySlotContents(index, held.isEmpty() ? ItemStack.EMPTY : Stacks.copyWithCount(held, button == 1 || !draft.processing() ? 1 : held.getCount()));
        }
    }

    /** A fluid or chemical in a processing recipe, shown as its bucket or its picture. */
    private ItemStack fluidSample(ResKey key, long mb) {
        ItemStack shown = Keys.in(Entities.registryAccess(player)).shown(key);
        if (shown.isEmpty()) return ItemStack.EMPTY;
        shown = Stacks.copyWithCount(shown, 1);
        Ghost.set(shown, new Ghost(key.id(), mb, false, List.of(), key.kind() == ResKey.Kind.GAS));
        return shown;
    }

    /** A click on an entry of the list, or on the empty part of the grid when {@code key} is null. */
    private void click(EntityPlayerMP p, @Nullable ResKey key, boolean right, boolean shift) {
        Network n = network();
        if (n == null) return;
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            if (key != null && key.kind() == ResKey.Kind.ITEM && allows(Right.TAKE)) take(n, key, right, shift);
        } else if (key != null && key.kind() == ResKey.Kind.FLUID && !right) {
            Fluid fluid = Keys.fluid(key);
            DataComponentPatch patch = Keys.in(Entities.registryAccess(p)).patch(key);
            if (fluid == null || patch == null) return;
            // A container that could take this fluid is never stored in its place.
            if (Platform.GET.fill(Stacks.copyWithCount(carried, 1), fluid, patch, Integer.MAX_VALUE) != null) fill(n, key, fluid, patch);
            else if (!empty(n)) store(n, carried.getCount());
        } else if (!right) {
            store(n, carried.getCount());
        } else if (!empty(n)) {
            store(n, 1);
        }
    }

    private void take(Network n, ResKey key, boolean half, boolean toInventory) {
        ItemStack one = Keys.in(Entities.registryAccess(player)).stack(key, 1);
        if (one.isEmpty()) one = UnknownItem.of(key);
        long most = Math.min(n.count(key), one.getMaxStackSize());
        int want = (int) (half ? (most + 1) / 2 : most);
        if (toInventory) want = Math.min(want, room(one));
        if (want <= 0) return;
        int got = (int) n.extract(null, 0, key, want, true);
        if (got <= 0) return;
        if (toInventory) Players.giveBack(inventory, Stacks.copyWithCount(one, got));
        else setCarried(Stacks.copyWithCount(one, got));
    }

    /** Moves what fits into the inventory. The rest stays on the stack, also in creative mode, which would discard it. */
    private void give(ItemStack stack) {
        int fits = Math.min(stack.getCount(), room(stack));
        if (fits > 0) inventory.addItemStackToInventory(stack.splitStack(fits));
    }

    private int room(ItemStack of) {
        int room = 0;
        for (ItemStack s : inventory.mainInventory) {
            if (s.isEmpty()) room += of.getMaxStackSize();
            else if (Stacks.isSameItemSameComponents(s, of)) room += s.getMaxStackSize() - s.getCount();
        }
        return room;
    }

    /** Stores as much of {@code amount} of the stack as fits, and shrinks the stack by that. */
    private void insert(Network n, ItemStack stack, int amount) {
        ResKey key = Keys.in(Entities.registryAccess(player)).of(stack);
        if (key != null && allows(Right.INSERT)) stack.shrink((int) n.insert(null, 0, key, amount, true));
    }

    private void store(Network n, int amount) {
        ItemStack carried = getCarried().copy();
        insert(n, carried, Math.min(amount, carried.getCount()));
        setCarried(carried);
    }

    /**
     * Pours one held container into the network, if all of it fits.
     *
     * @return false if the held item holds no fluid
     */
    private boolean empty(Network n) {
        var held = Platform.GET.drain(Stacks.copyWithCount(getCarried(), 1));
        if (held == null) return false;
        ResKey key = Keys.in(Entities.registryAccess(player)).of(held.fluid(), held.patch());
        if (key != null && allows(Right.INSERT) && n.insertWhole(key, held.amount())) swap(held.left());
        return true;
    }

    /** Fills one held container with what is stored. A container that cannot be filled as far as it takes stays as it was. */
    private void fill(Network n, ResKey key, Fluid fluid, DataComponentPatch patch) {
        if (!allows(Right.TAKE)) return;
        var filled = Platform.GET.fill(Stacks.copyWithCount(getCarried(), 1), fluid, patch, n.count(key));
        if (filled == null || n.extract(null, 0, key, filled.amount(), false) < filled.amount()) return;
        n.extract(null, 0, key, filled.amount(), true);
        swap(filled.result());
    }

    /** One of the held containers becomes {@code into}. */
    private void swap(ItemStack into) {
        ItemStack carried = getCarried().copy();
        carried.shrink(1);
        if (carried.isEmpty()) {
            setCarried(into);
        } else {
            setCarried(carried);
            Players.giveBack(inventory, into);
        }
    }

    @Override public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        if (!(player instanceof EntityPlayerMP)) return ItemStack.EMPTY;
        Slot slot = inventorySlots.get(index);
        if (!slot.getHasStack() || slot.inventory != inventory && !slot.canTakeStack(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getStack().copy();
        Network n = network();
        if (slot.inventory == inventory) {
            if (Stacks.is(stack, Terminals.VIEW_CARD.get())) toCards(stack);
            if (pattern() && Stacks.is(stack, RecipeStick.ITEM.get())) toSticks(stack);
            if (!stack.isEmpty() && n != null) insert(n, stack, stack.getCount());
        } else {
            if (n != null && crafting() && index >= FIRST_GRID && index < RESULT) insert(n, stack, stack.getCount());
            give(stack);
        }
        if (stack.getCount() != slot.getStack().getCount()) slot.putStack(stack);
        // Everything that can move has moved, so there is nothing for the game to repeat.
        return ItemStack.EMPTY;
    }

    private void toCards(ItemStack stack) {
        for (int i = 0; i < CARDS && !stack.isEmpty(); i++) {
            Slot s = inventorySlots.get(i);
            if (!s.getHasStack() && s.isItemValid(stack)) s.putStack(stack.splitStack(1));
        }
    }

    private void toSticks(ItemStack stack) {
        Slot into = inventorySlots.get(blank(stack) ? STICK : WRITTEN);
        ItemStack there = into.getStack();
        if (!into.isItemValid(stack) || !there.isEmpty() && !Stacks.isSameItemSameComponents(there, stack)) return;
        int fits = Math.min(stack.getCount(), into.getItemStackLimit(stack) - there.getCount());
        if (fits > 0) into.putStack(Stacks.copyWithCount(stack.splitStack(fits), there.getCount() + fits));
    }

    // ------------------------------------------------------------------ the grid
    private void preview(EntityPlayerMP p) {
        IInventory from = pattern() ? ghosts : grid;
        List<ItemStack> now = copies(from, 0, from == ghosts ? GRID + OUTPUTS : GRID);
        if (same(now, seenGrid)) return;
        seenGrid = now;
        GridCraft craft = GridCraft.of(p.getServerWorld(), from);
        result.setInventorySlotContents(0, craft == null ? ItemStack.EMPTY : craft.result());
    }

    /** One click on the result: one craft onto the cursor, or with shift up to a stack into the inventory. */
    private void craft(EntityPlayerMP p, ClickType input) {
        Network n = network();
        if (n == null || !crafting() || !allows(Right.TAKE) || input != ClickType.PICKUP && input != ClickType.QUICK_MOVE) return;
        ItemStack first = ItemStack.EMPTY;
        int made = 0;
        do {
            GridCraft craft = GridCraft.of(p.getServerWorld(), grid);
            if (craft == null) break;
            ItemStack out = craft.result();
            if (first.isEmpty()) first = out.copy();
            else if (!Stacks.isSameItemSameComponents(first, out)) break;
            ItemStack held = getCarried();
            if (input == ClickType.PICKUP) {
                if (!held.isEmpty() && (!Stacks.isSameItemSameComponents(held, out) || held.getCount() + out.getCount() > held.getMaxStackSize())) break;
            } else if (made + out.getCount() > out.getMaxStackSize() || room(out) < out.getCount()) {
                break;
            }
            made += out.getCount();
            out.onCrafting(p.world, p, out.getCount());
            for (int i = 0; i < GRID; i++) {
                ItemStack used = Stacks.copyWithCount(grid.getStackInSlot(i), 1);
                if (!used.isEmpty()) Hooks.CRAFTED.forEach(hook -> hook.accept(p, used));
            }
            use(n, craft);
            if (input == ClickType.QUICK_MOVE) Players.giveBack(inventory, out);
            else setCarried(Stacks.copyWithCount(out, getCarried().getCount() + out.getCount()));
        } while (input == ClickType.QUICK_MOVE);
        preview(p);
    }

    /** Takes one of each ingredient, refills the grid from the network and puts back what the recipe leaves. */
    private void use(Network n, GridCraft craft) {
        List<ItemStack> left = craft.remainders();
        Keys keys = Keys.in(Entities.registryAccess(player));
        for (int i = 0; i < GRID; i++) {
            ItemStack cell = grid.getStackInSlot(i).copy(), remainder = left.get(i).copy();
            if (cell.isEmpty()) continue;
            ResKey key = keys.of(cell);
            // A tool that comes back worn is not replaced from storage.
            boolean comesBack = ItemStack.areItemsEqual(cell, remainder);
            cell.shrink(1);
            if (!comesBack && key != null && n.extract(null, 0, key, 1, true) == 1) {
                if (cell.isEmpty()) cell = keys.stack(key, 1);
                else cell.grow(1);
            }
            if (!remainder.isEmpty()) {
                if (cell.isEmpty()) {
                    cell = remainder;
                } else if (Stacks.isSameItemSameComponents(cell, remainder) && cell.getCount() + remainder.getCount() <= cell.getMaxStackSize()) {
                    cell.grow(remainder.getCount());
                } else {
                    insert(n, remainder, remainder.getCount());
                    if (!remainder.isEmpty()) Players.giveBack(inventory, remainder);
                }
            }
            grid.setInventorySlotContents(i, cell);
        }
    }

    /** Empties the grid into the network, or into the inventory. What does not fit stays. */
    private void clearGrid(boolean toNetwork) {
        Network n = network();
        if (!crafting() || n == null || !allows(toNetwork ? Right.INSERT : Right.TAKE)) return;
        for (int i = 0; i < GRID; i++) {
            ItemStack stack = grid.getStackInSlot(i).copy();
            if (stack.isEmpty()) continue;
            if (toNetwork) insert(n, stack, stack.getCount());
            else give(stack);
            grid.setInventorySlotContents(i, stack);
        }
    }

    /**
     * Lays out a recipe from a recipe viewer. Each cell names what it accepts, and gets the first of those that the
     * inventory or the network holds.
     */
    private void fillGrid(List<List<ResKey>> cells, boolean stacks) {
        Network n = network();
        if (!crafting() || n == null || !allows(Right.TAKE)) return;
        clearGrid(allows(Right.INSERT));
        Keys keys = Keys.in(Entities.registryAccess(player));
        for (int round = 0; round < (stacks ? 64 : 1); round++) {
            for (int i = 0; i < Math.min(GRID, cells.size()); i++) {
                ItemStack cell = grid.getStackInSlot(i);
                if (cell.getCount() != round || round > 0 && round >= cell.getMaxStackSize()) continue;
                for (ResKey key : cells.get(i)) {
                    if (!cell.isEmpty() && !key.equals(keys.of(cell))) continue;
                    ItemStack one = keys.stack(key, 1);
                    if (one.isEmpty() || !fromInventory(one) && n.extract(null, 0, key, 1, true) != 1) continue;
                    grid.setInventorySlotContents(i, Stacks.copyWithCount(one, round + 1));
                    break;
                }
            }
        }
    }

    private boolean fromInventory(ItemStack one) {
        for (ItemStack s : inventory.mainInventory) {
            if (Stacks.isSameItemSameComponents(s, one) && (access == null || !access.isOpener(s))) {
                s.shrink(1);
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ recipe files
    /**
     * Writes the samples as a file, to a stick, to the drives or to both. A stick already in the written slot gets the new file
     * in place of its old one.
     */
    private void writeFile(EntityPlayerMP p) {
        if (!pattern() || !allows(Right.CRAFT)) return;
        if (draft.processing() && draft.maker().isBlank()) { note("no_maker"); return; }
        Recipe recipe = draft.processing()
                ? RecipeWriter.processing(p.getServerWorld(), copies(ghosts, 0, GRID), copies(ghosts, GRID, OUTPUTS), draft.maker())
                : RecipeWriter.crafting(p.getServerWorld(), ghosts);
        if (recipe == null) { note("no_recipe"); return; }
        ItemStack written = RecipeStick.write(recipe);
        if (!draft.file().isEmpty()) Stacks.set(written, RecipeStick.FILE.get(), draft.file());
        Stacks.set(written, RecipeStick.LAYOUT.get(), ItemContainerContents.fromItems(copies(ghosts, 0, draft.processing() ? GRID + OUTPUTS : GRID)));
        note("saved");
        saved = RecipeStick.file(written);
        if (draft.to() != Draft.To.STICK && !onDrives(p, written)) note("no_room");
        if (draft.to() != Draft.To.DRIVES && !onStick(written)) note("no_stick");
    }

    private void note(String what) { note = what; }

    private boolean onDrives(EntityPlayerMP p, ItemStack written) {
        Network n = network();
        return n != null && allows(Right.INSERT) && RecipeFiles.save(n, Entities.registryAccess(p), written);
    }

    private boolean onStick(ItemStack written) {
        ItemStack blank = grid.getStackInSlot(TerminalAccess.STICK);
        boolean again = !grid.getStackInSlot(TerminalAccess.WRITTEN).isEmpty();
        if (!again && !blank(blank)) return false;
        seenStick = written.copy();
        if (!again) grid.setInventorySlotContents(TerminalAccess.STICK, Stacks.copyWithCount(blank, blank.getCount() - 1));
        grid.setInventorySlotContents(TerminalAccess.WRITTEN, written);
        return true;
    }

    /** Opens the file on a stick that the player has just put in, so that it can be changed. */
    private void openStick() {
        ItemStack now = grid.getStackInSlot(TerminalAccess.WRITTEN);
        if (ItemStack.areItemStacksEqual(now, seenStick)) return;
        seenStick = now.copy();
        load(now);
    }

    private void load(ItemStack stick) {
        Recipe recipe = RecipeStick.read(stick);
        ItemContainerContents layout = Stacks.get(stick, RecipeStick.LAYOUT.get());
        if (recipe == null || layout == null) return;
        draft.clear();
        draft.processing(!recipe.fabricated());
        draft.maker(recipe.maker());
        draft.file(Stacks.getOrDefault(stick, RecipeStick.FILE.get(), ""));
        layout.copyInto(ghosts.getItems());
        ghosts.markDirty();
        note = "";
    }

    /** The file that the client named, if it still is where the client saw it. */
    private @Nullable FileRow row(int index, String name) {
        Network n = network();
        List<FileRow> rows = n == null ? List.of() : FileRow.of(n);
        return index >= 0 && index < rows.size() && rows.get(index).name().equals(name) ? rows.get(index) : null;
    }

    private static List<Place> places(Network n, ResKey key) {
        Map<NetDevice, Long> found = new LinkedHashMap<>();
        for (Mount m : n.mounts()) {
            long here = m.store().count(key);
            if (here > 0) found.merge(m.device(), here, Long::sum);
        }
        return found.entrySet().stream().map(e -> new Place(PortPlate.nameOf(e.getKey()), e.getValue())).limit(8).toList();
    }

    /** Sets a crafting recipe from a recipe viewer. Each cell shows the first of its choices that the network holds. */
    private void fillDraft(List<List<ResKey>> cells) {
        Network n = network();
        Keys keys = Keys.in(Entities.registryAccess(player));
        draft.clear();
        draft.processing(false);
        for (int i = 0; i < Math.min(GRID, cells.size()); i++) {
            List<ResKey> options = cells.get(i);
            if (options.isEmpty()) continue;
            ResKey key = options.stream().filter(k -> n != null && n.count(k) > 0).findFirst().orElse(options.getFirst());
            ghosts.setInventorySlotContents(i, keys.stack(key, 1));
        }
    }

    private String suggested() {
        ItemStack made = draft.processing() ? copies(ghosts, GRID, OUTPUTS).stream().filter(s -> !s.isEmpty()).findFirst().orElse(ItemStack.EMPTY) : result.getStackInSlot(0);
        ResKey key = made.isEmpty() ? null : Ghost.of(made).chemical() ? RecipeWriter.key(Keys.in(Entities.registryAccess(player)), made) : Keys.in(Entities.registryAccess(player)).of(made);
        return key == null ? "" : RecipeStick.named(key);
    }

    // ------------------------------------------------------------------ craft requests
    private void ask(ResKey key, long amount) {
        Network n = network();
        if (n == null || amount <= 0) return;
        if (!allows(Right.CRAFT) || !n.networks.craft().book(n).containsKey(key)) {
            if (player instanceof EntityPlayerMP p) Sounds.tell(p, Sounds.BOOP);
            return;
        }
        asked = key;
        askedAmount = Math.min(amount, Terminals.MAX_CRAFT.get());
        stockChanged = false;
        replan(n);
    }

    private void replan(Network n) {
        if (pending != null) pending.cancel(false);
        plan = null;
        planFailed = false;
        pending = n.networks.craft().plan(n, asked, askedAmount);
    }

    private void finishPlanning(EntityPlayerMP to) {
        if (pending == null || !pending.isDone()) return;
        // The runner has logged a failed plan; the screen is told, so that it does not wait for ever.
        planFailed = pending.isCompletedExceptionally() || pending.isCancelled();
        plan = planFailed ? null : pending.join();
        pending = null;
        // A plan made again after a refused order has had its answer.
        if (!stockChanged && (plan == null || !plan.canStart())) Sounds.tell(to, Sounds.BOOP);
        syncSoon();
    }

    private void start(EntityPlayerMP p) {
        Network n = network();
        if (n == null || plan == null) return;
        if (!plan.canStart() || !allows(Right.CRAFT)) {
            Sounds.tell(p, Sounds.BOOP);
            return;
        }
        Job job = n.networks.craft().start(n, plan);
        if (job == null) {
            Sounds.tell(p, Sounds.BOOP);
            stockChanged = true;
            replan(n);
        } else {
            Sounds.tell(p, Sounds.BEEP);
            NetDevice at = access.device();
            if (at != null) n.networks.craft().ordered(job, p, at.level(), at.pos());
            plan = null;
            stockChanged = false;
        }
    }

    private void cancelPlan() {
        if (pending != null) pending.cancel(false);
        pending = null;
        plan = null;
        stockChanged = false;
    }

    // ------------------------------------------------------------------ actions
    @Override protected void action(EntityPlayerMP p, int action, RegistryFriendlyByteBuf buf) {
        switch (action) {
            case CLICK -> {
                int id = buf.readVarInt() - 1;
                boolean right = buf.readByte() == 1, shift = buf.readBoolean();
                ResKey key = id < 0 ? null : listing.key(id);
                // A number that names nothing is an entry that has gone, or a forged message.
                if (id == -1 || key != null) click(p, key, right, shift);
            }
            case ASK -> {
                ResKey key = listing.key(buf.readVarInt());
                long amount = buf.readVarLong();
                if (key != null) ask(key, amount);
            }
            case START -> start(p);
            case CANCEL_PLAN -> cancelPlan();
            case SHOW_JOBS -> showJobs = buf.readBoolean();
            case CANCEL_JOB -> {
                int id = buf.readVarInt();
                Network n = network();
                if (n != null && allows(Right.CRAFT)) Jobs.cancel(n, id);
            }
            case WRITE_STICK -> writeFile(p);
            case TO -> {
                int to = buf.readVarInt();
                if (pattern() && allows(Right.CRAFT) && to >= 0 && to < Draft.To.values().length) draft.to(Draft.To.values()[to]);
            }
            case SHOW_FILES -> showFiles = buf.readBoolean();
            case OPEN_FILE -> {
                FileRow row = row(buf.readVarInt(), buf.readUtf(64));
                if (row != null && pattern() && allows(Right.CRAFT)) load(row.stack());
            }
            case DELETE_FILE -> {
                FileRow row = row(buf.readVarInt(), buf.readUtf(64));
                if (row != null && row.drives() && allows(Right.CRAFT) && allows(Right.TAKE)) RecipeFiles.delete(network(), Keys.in(Entities.registryAccess(p)).of(row.stack()));
            }
            case WHERE -> placesOf = buf.readVarInt() - 1;
            case CLEAR_NETWORK -> clearGrid(true);
            case CLEAR_INVENTORY -> clearGrid(false);
            case MODE -> {
                boolean to = buf.readBoolean();
                if (pattern() && allows(Right.CRAFT)) draft.processing(to);
            }
            case MAKER -> {
                String name = buf.readUtf(32).strip();
                if (pattern() && allows(Right.CRAFT)) draft.maker(name);
            }
            case FILE -> {
                String name = RecipeStick.clean(buf.readUtf(64));
                if (pattern() && allows(Right.CRAFT)) draft.file(name);
            }
            case CLEAR_DRAFT -> {
                if (pattern() && allows(Right.CRAFT)) draft.clear();
            }
            case FILL -> {
                boolean stacks = buf.readBoolean();
                List<List<ResKey>> cells = new ArrayList<>();
                for (int i = 0, n = Math.min(GRID, buf.readVarInt()); i < n; i++) {
                    List<ResKey> options = new ArrayList<>();
                    for (int j = 0, m = Math.min(64, buf.readVarInt()); j < m; j++) options.add(TerminalWire.readKey(buf));
                    cells.add(options);
                }
                if (!pattern()) fillGrid(cells, stacks);
                else if (allows(Right.CRAFT)) fillDraft(cells);
            }
            case FILL_PROCESSING -> {
                if (!pattern() || !allows(Right.CRAFT)) return;
                Keys keys = Keys.in(Entities.registryAccess(p));
                draft.clear();
                draft.processing(true);
                for (int i = 0; i < GRID + OUTPUTS; i++) {
                    if (!buf.readBoolean()) continue;
                    ResKey key = TerminalWire.readKey(buf);
                    long count = buf.readVarLong();
                    List<String> options = new ArrayList<>();
                    for (int j = 0, n = Math.min(64, buf.readVarInt()); j < n; j++) options.add(TerminalWire.readKey(buf).id());
                    if (key.kind() != ResKey.Kind.ITEM) {
                        // The client names the amount, so it is held to what a card may move.
                        if (count > 0) ghosts.setInventorySlotContents(i, fluidSample(key, Math.min(count, CardSettings.MOST_AMOUNT)));
                        continue;
                    }
                    ItemStack one = keys.stack(key, 1);
                    if (one.isEmpty()) continue;
                    ItemStack sample = Stacks.copyWithCount(one, (int) Math.clamp(count, 1, one.getMaxStackSize()));
                    Ghost.set(sample, new Ghost("", 0, false, options));
                    ghosts.setInventorySlotContents(i, sample);
                }
            }
            default -> {}
        }
        syncSoon();
    }

    // ------------------------------------------------------------------ requests from a recipe viewer, on the client
    /** Asks for the grid to be laid out. Each of the nine cells lists what it accepts, and an empty list leaves it empty. */
    public void requestGrid(List<List<ResKey>> cells, boolean stacks) {
        send(FILL, buf -> {
            buf.writeBoolean(stacks);
            buf.writeVarInt(cells.size());
            for (List<ResKey> options : cells) {
                buf.writeVarInt(options.size());
                options.forEach(key -> TerminalWire.writeKey(buf, key));
            }
        });
    }

    /** One sample of a processing recipe from a recipe viewer: an item or a fluid, and other items that will do in its place. */
    public record Sample(ResKey key, long amount, List<ResKey> options) {}

    /** Asks for a processing recipe to be set: up to nine inputs and three outputs. */
    public void requestProcessing(List<Sample> inputs, List<Sample> outputs) {
        send(FILL_PROCESSING, buf -> {
            for (int i = 0; i < GRID + OUTPUTS; i++) {
                List<Sample> side = i < GRID ? inputs : outputs;
                int at = i < GRID ? i : i - GRID;
                buf.writeBoolean(at < side.size());
                if (at >= side.size()) continue;
                Sample s = side.get(at);
                TerminalWire.writeKey(buf, s.key());
                buf.writeVarLong(s.amount());
                List<ResKey> others = s.options().stream().filter(k -> !k.equals(s.key()) && k.kind() == ResKey.Kind.ITEM).limit(64).toList();
                buf.writeVarInt(others.size());
                others.forEach(k -> TerminalWire.writeKey(buf, k));
            }
        });
    }

    // ------------------------------------------------------------------ what both sides see
    @Override protected void write(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(draft.processing());
        buf.writeUtf(draft.maker());
        buf.writeUtf(draft.file());
        buf.writeUtf(suggested());
        buf.writeEnum(draft.to());
        buf.writeUtf(note);
        buf.writeUtf(down);
        buf.writeUtf(saved);
        FileRow.write(buf, files);
        buf.writeVarInt(placesOf + 1);
        buf.writeVarInt(places.size());
        for (Place at : places) {
            ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, at.name());
            buf.writeVarLong(at.count());
        }
        status.write(buf);
        buf.writeBoolean(planning);
        buf.writeBoolean(planFailed);
        buf.writeBoolean(stockChanged);
        buf.writeBoolean(mayCraft);
        buf.writeBoolean(planView != null);
        if (planView != null) planView.write(buf);
        Jobs.write(buf, jobRows);
    }

    @Override public void read(RegistryFriendlyByteBuf buf) {
        draft.processing(buf.readBoolean());
        draft.maker(buf.readUtf());
        draft.file(buf.readUtf());
        suggested = buf.readUtf();
        draft.to(buf.readEnum(Draft.To.class));
        note = buf.readUtf();
        down = buf.readUtf();
        saved = buf.readUtf();
        files = FileRow.read(buf);
        placesOf = buf.readVarInt() - 1;
        List<Place> found = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) found.add(new Place(ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf), buf.readVarLong()));
        places = found;
        status = TerminalStatus.read(buf);
        planning = buf.readBoolean();
        planFailed = buf.readBoolean();
        stockChanged = buf.readBoolean();
        mayCraft = buf.readBoolean();
        planView = buf.readBoolean() ? PlanView.read(buf) : null;
        jobRows = Jobs.read(buf);
    }

    /** The recipe in the lower part of a pattern terminal. */
    public Draft draft() { return draft; }
    /** Client side: the name the file gets if the player gives none. */
    public String suggestedFile() { return suggested; }
    /** What came of the last try to write a file: the end of a text's name, or empty. */
    public String note() { return note; }
    public String saved() { return saved; }
    /** Why there is nothing to show: the end of a text's name, or empty. */
    public String down() { return down; }
    public List<FileRow> files() { return files; }
    /** Client side: where this entry is stored, once the server has said so. */
    public List<Place> places(int id) { return placesOf == id ? places : List.of(); }
    public TerminalStatus status() { return status; }
    /** True while a plan is being worked out. */
    public boolean planning() { return access == null ? planning : pending != null; }
    /** True if planning threw, which the server log has the reason for. */
    public boolean planFailed() { return planFailed; }
    /** True if stock changed between the plan and the start, so it was planned again. */
    public boolean stockChanged() { return stockChanged; }
    public boolean mayCraft() { return mayCraft; }
    /** Server side: the plan that Start would run. */
    public @Nullable Plan plan() { return plan; }
    /** Client side: the plan as shown. */
    public @Nullable PlanView planView() { return planView; }
    public List<Jobs.Row> jobRows() { return jobRows; }
}
