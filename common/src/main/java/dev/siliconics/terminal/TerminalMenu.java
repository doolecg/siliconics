package dev.siliconics.terminal;

import dev.siliconics.mc.SlotList;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.core.Maths;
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
import net.minecraft.core.RegistryAccess;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import dev.siliconics.mc.ItemContainerContents;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

/**
 * The screen of any terminal. The server owns every rule: the client names an entry by the number it was sent, and each
 * action checks the right it needs.
 */
public final class TerminalMenu extends SyncedMenu {
    /** Sends one packet of the item list. */
    public interface Sender { void send(ServerPlayer to, byte[] data); }

    public static final int CLICK = 0, ASK = 1, START = 2, SHOW_JOBS = 3, CANCEL_JOB = 4, WRITE_STICK = 5,
            CLEAR_NETWORK = 6, CLEAR_INVENTORY = 7, MODE = 8, MAKER = 9, CANCEL_PLAN = 10, FILL = 11, FILL_PROCESSING = 12,
            FILE = 13, CLEAR_DRAFT = 14, TO = 15, SHOW_FILES = 16, OPEN_FILE = 17, DELETE_FILE = 18, WHERE = 19, AMOUNT = 20, SCALE = 21;

    /** Where some of an entry is stored, and how much. */
    public record Place(Component name, long count) {}

    private static final int CARDS = TerminalAccess.CARDS, GRID = TerminalAccess.GRID, INPUTS = Draft.INPUTS, OUTPUTS = Draft.OUTPUTS;
    private static final int FIRST_GRID = CARDS;
    public static final int RESULT = FIRST_GRID + GRID, STICK = RESULT + 1, GHOST_INPUT = STICK + 1, GHOST_OUTPUT = GHOST_INPUT + INPUTS;
    private static final int GHOST_END = GHOST_OUTPUT + OUTPUTS;
    public static final int WRITTEN = GHOST_END;

    public static final int COLUMNS = 10, LEFT = Layout.MARGIN, BAR = LEFT + COLUMNS * Layout.SLOT + Layout.GAP, BAR_WIDE = 12, WIDTH = BAR + BAR_WIDE + Layout.MARGIN,
            GRID_TOP = Layout.TOP + Layout.BUTTON + Layout.GAP;
    /** Beside the nine slots of a recipe, from the left: two buttons, what it makes, and the sticks. The view cards stand at the right edge. */
    public static final int CLEAR_X = LEFT + 3 * Layout.SLOT + Layout.GAP, MADE_X = CLEAR_X + Layout.ICON + Layout.GAP, STICKS_X = MADE_X + Layout.SLOT + Layout.GAP, CARDS_X = WIDTH - Layout.MARGIN - Layout.SLOT;
    private static final int PACKET_BYTES = 30_000, SEND_EVERY = 4, CRAFTABLE_EVERY = 20;

    /** The rows of a recipe that a pattern terminal shows at a time, with three inputs and one output in each, and the furthest it scrolls. */
    public static final int RECIPE_ROWS = 3, RECIPE_SCROLL = OUTPUTS - RECIPE_ROWS;

    /** The menu slot of a cell of the crafting grid, 0 to 8. */
    public static int gridSlot(int cell) { return FIRST_GRID + cell; }

    /** Rows of the item grid. The client sets this from its config; the server does not care where slots are drawn. */
    public static ToIntFunction<TerminalKind> visibleRows = kind -> 6;

    public final TerminalKind kind;
    private final @Nullable TerminalAccess access;
    private final Sender sender;
    private final Inventory inventory;
    private int rows;
    /** Client side: the row of the recipe at the top. The server takes a click on any sample and does not know which are in view. */
    private int recipeRow;

    private final Container cards, grid;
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
    private int cleared, placesOf = -1;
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
    private @Nullable GridCraft lastCraft;
    /** The written stick as last seen. A different one that the player puts in is opened. */
    private ItemStack seenStick;
    private boolean closed, showJobs, showFiles;
    private int age;
    private @Nullable CompletableFuture<Plan> pending;
    private @Nullable Plan plan;
    private @Nullable ResKey asked;
    private long askedAmount;

    public TerminalMenu(int id, Inventory inventory, TerminalAccess access, Sender sender) {
        this(id, inventory, access, access.screen(), sender);
    }

    public TerminalMenu(int id, Inventory inventory, TerminalAccess access) {
        this(id, inventory, access, access.screen(), null);
    }

    /** The client's copy. */
    TerminalMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) { this(id, inventory, null, buf.readEnum(TerminalKind.class), null); }

    private TerminalMenu(int id, Inventory inventory, @Nullable TerminalAccess access, TerminalKind kind, @Nullable Sender sender) {
        super(Terminals.MENU.get(), id, inventory);
        this.inventory = inventory;
        this.access = access;
        this.kind = kind;
        this.sender = sender != null ? sender : (to, data) -> Packets.send(to, "terminal", buf -> { buf.writeVarInt(containerId); buf.writeBytes(data); });
        cards = access != null ? access.cards() : new SimpleContainer(CARDS);
        grid = access != null && access.grid() != null ? access.grid() : new SimpleContainer(TerminalAccess.CRAFTING_SLOTS);
        draft = access != null && access.draft() != null ? access.draft() : new Draft(() -> {});
        ghosts = draft.samples;
        seenStick = grid.getItem(TerminalAccess.WRITTEN).copy();
        rows = visibleRows.applyAsInt(kind);
        for (Slot s : layout()) addSlot(s);
        playerSlots(inventory, Layout.playerX(WIDTH), inventoryTop());
    }

    // ------------------------------------------------------------------ layout
    /** Top of the part below the item grid. */
    public int bottom() { return GRID_TOP + rows * Layout.SLOT + Layout.GAP; }
    public int inventoryTop() { return Layout.playerY(bottom() + kind.height); }
    public int height() { return Layout.height(inventoryTop()); }
    public int rows() { return rows; }
    public int recipeRow() { return recipeRow; }

    private List<Slot> layout() {
        List<Slot> out = new ArrayList<>();
        int b = bottom();
        for (int i = 0; i < CARDS; i++) {
            out.add(new Stored(cards, i, kind == TerminalKind.PLAIN ? LEFT + 1 + i * 18 : CARDS_X + 1, kind == TerminalKind.PLAIN ? b + 1 : b + 1 + i * 18) {
                @Override public boolean mayPlace(ItemStack stack) { return ViewFilterCard.fits(stack) && super.mayPlace(stack); }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        if (kind == TerminalKind.PLAIN) return out;
        for (int i = 0; i < GRID; i++) {
            out.add(new Stored(grid, i, LEFT + 1 + i % 3 * 18, b + 1 + i / 3 * 18) {
                @Override public boolean isActive() { return crafting(); }
            });
        }
        out.add(new Shown(result, 0, MADE_X + 1, b + 19, () -> crafting() || !draft.processing()));
        out.add(new Stored(grid, TerminalAccess.STICK, STICKS_X + 1, b + 1) {
            @Override public boolean mayPlace(ItemStack stack) { return blank(stack) && super.mayPlace(stack); }
            @Override public boolean isActive() { return pattern(); }
        });
        for (int i = 0; i < INPUTS; i++) {
            int row = i / 3 - recipeRow;
            boolean cell = i < GRID;
            out.add(new Shown(ghosts, i, LEFT + 1 + i % 3 * 18, b + 1 + row * 18, () -> pattern() && inView(row) && (cell || draft.processing())));
        }
        for (int i = 0; i < OUTPUTS; i++) {
            int row = i - recipeRow;
            out.add(new Shown(ghosts, INPUTS + i, MADE_X + 1, b + 1 + row * 18, () -> pattern() && inView(row) && draft.processing()));
        }
        out.add(new Stored(grid, TerminalAccess.WRITTEN, CARDS_X - Layout.GAP - Layout.SLOT + 1, b + 1) {
            @Override public boolean mayPlace(ItemStack stack) { return permits(Right.CRAFT) && RecipeStick.read(stack) != null && super.mayPlace(stack); }
            @Override public int getMaxStackSize() { return 1; }
            @Override public int getMaxStackSize(ItemStack stack) { return 1; }
            @Override public boolean isActive() { return pattern(); }
        });
        return out;
    }

    private static boolean inView(int row) { return row >= 0 && row < RECIPE_ROWS; }
    private boolean crafting() { return kind == TerminalKind.CRAFTING; }
    private boolean pattern() { return kind == TerminalKind.PATTERN; }
    private static boolean blank(ItemStack stack) { return stack.is(RecipeStick.ITEM.get()) && RecipeStick.read(stack) == null; }

    /** Client side: moves every slot to suit a grid of this many rows, and a recipe with this row at the top. The screen then makes its slots again. */
    public void relayout(int rows, int recipeRow) {
        this.rows = rows;
        this.recipeRow = Maths.clamp(recipeRow, 0, RECIPE_SCROLL);
        List<Slot> fresh = layout();
        int top = inventoryTop(), left = Layout.playerX(WIDTH);
        for (int i = 0; i < 36; i++) {
            fresh.add(i < 27 ? new Slot(inventory, 9 + i, left + i % 9 * 18, top + i / 9 * 18)
                    : new Slot(inventory, i - 27, left + (i - 27) * 18, top + 58));
        }
        for (int i = 0; i < fresh.size(); i++) {
            fresh.get(i).index = i;
            slots.set(i, fresh.get(i));
        }
    }

    /** A slot that keeps what is put in it, with the rights of the network in front. */
    private class Stored extends Slot {
        Stored(Container container, int slot, int x, int y) { super(container, slot, x, y); }
        @Override public boolean mayPlace(ItemStack stack) { return isActive() && permits(Right.INSERT) && (access == null || access.accepts(stack)); }
        @Override public boolean mayPickup(Player player) { return isActive() && permits(Right.TAKE); }
    }

    /** A slot that only shows something. Clicks on it are handled by the menu. */
    /** Whether a slot holds a sample of the recipe being written. */
    public boolean isSample(Slot slot) { return slot instanceof Shown && slot.container == ghosts && slot.isActive(); }

    private class Shown extends Slot {
        private final BooleanSupplier active;
        Shown(Container container, int slot, int x, int y, BooleanSupplier active) {
            super(container, slot, x, y);
            this.active = active;
        }
        @Override public boolean mayPlace(ItemStack stack) { return false; }
        @Override public boolean mayPickup(Player player) { return false; }
        @Override public boolean isActive() { return active.getAsBoolean(); }
    }

    // ------------------------------------------------------------------ rights
    /** The network to show, or null while there is none or nothing on it can run a terminal. */
    private @Nullable Network network() {
        Network n = access == null ? null : access.network();
        return n == null || Terminals.NEEDS_COMPUTER.get() && !n.hasComputer() ? null : n;
    }

    private boolean allows(Right right) {
        NetDevice d = access == null ? null : access.device();
        return d != null && player instanceof ServerPlayer p && d.networks().allows(p, d.id(), right);
    }

    /** The client does not know its rights, so it lets the server correct it. */
    private boolean permits(Right right) { return access == null || allows(right); }

    @Override public boolean stillValid(Player player) { return access == null || access.stillValid(player) && allows(Right.VIEW); }

    // ------------------------------------------------------------------ the list
    private void count(ResKey key, long amount) {
        if (shown.test(key)) listing.count(key, amount);
    }

    @Override public void broadcastChanges() {
        if (!closed && player instanceof ServerPlayer to && access != null) tick(to);
        super.broadcastChanges();
    }

    private void tick(ServerPlayer to) {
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

    private void send(ServerPlayer to, boolean reset) {
        while (reset || listing.pending()) {
            List<Listing.Line> lines = listing.take(PACKET_BYTES);
            if (lines.isEmpty() && !reset) return;
            boolean first = reset;
            sender.send(to, Packets.pack(to.level().registryAccess(), buf -> TerminalWire.write(buf, first, lines)));
            reset = false;
        }
    }

    @Override public void removed(Player player) {
        super.removed(player);
        closed = true;
        if (watched != null) watched.unwatch(watcher);
        watched = null;
        if (pending != null) pending.cancel(false);
    }

    private static List<ItemStack> copies(Container from, int first, int count) {
        List<ItemStack> out = new ArrayList<>(count);
        for (int i = first; i < first + count; i++) out.add(from.getItem(i).copy());
        return out;
    }

    private static boolean same(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        return true;
    }

    // ------------------------------------------------------------------ clicks
    @Override public void clicked(int slot, int button, ClickType input, Player player) {
        if (access != null && movesOpener(slot, button, input)) return;
        if (kind == TerminalKind.PLAIN || slot != RESULT && (slot < GHOST_INPUT || slot >= GHOST_END)) {
            super.clicked(slot, button, input, player);
        } else if (player instanceof ServerPlayer p && stillValid(p)) {
            if (slot == RESULT) craft(p, input);
            else if (pattern()) ghost(slot - GHOST_INPUT, button, input);
        }
    }

    /** Whether a click would move the item the screen works from, as a hand-held terminal does. */
    private boolean movesOpener(int slot, int button, ClickType input) {
        if (slot >= 0 && slot < slots.size() && access.isOpener(slots.get(slot).getItem())) return true;
        return input == ClickType.SWAP && button >= 0 && button < inventory.getContainerSize() && access.isOpener(inventory.getItem(button));
    }

    @Override public boolean canDragTo(Slot slot) { return !(slot instanceof Shown); }
    @Override public boolean canTakeItemForPickAll(ItemStack carried, Slot slot) { return !(slot instanceof Shown); }

    /**
     * Sets a sample. In a processing recipe, a click with a filled container sets its fluid, and a right click the container itself,
     * and a sneaking right click on an input marks it as coming back after every run.
     */
    private void ghost(int index, int button, ClickType input) {
        if (!allows(Right.CRAFT) || index >= GRID && !draft.processing()) return;
        if (input == ClickType.QUICK_MOVE) {
            ItemStack there = ghosts.getItem(index);
            if (button == 1 && draft.processing() && index < INPUTS && !there.isEmpty()) {
                ItemStack marked = there.copy();
                Ghost.set(marked, Ghost.of(there).kept(!Ghost.of(there).kept()));
                ghosts.setItem(index, marked);
            } else {
                ghosts.setItem(index, ItemStack.EMPTY);
            }
        } else if (input == ClickType.PICKUP) {
            ItemStack held = getCarried();
            var fluid = button == 0 && draft.processing() && !held.isEmpty() ? Platform.GET.drain(held.copyWithCount(1)) : null;
            ResKey key = fluid == null ? null : Keys.in(player.level().registryAccess()).of(fluid.fluid(), fluid.patch());
            if (key != null) {
                ghosts.setItem(index, fluidSample(key, fluid.amount()));
                return;
            }
            var chemical = button == 1 && draft.processing() ? Platform.GET.chemicals().in(held) : null;
            if (chemical != null) {
                ghosts.setItem(index, fluidSample(chemical.key(), chemical.amount()));
                return;
            }
            sample(index, held.isEmpty() ? ItemStack.EMPTY : held.copyWithCount(button == 1 || !draft.processing() ? 1 : held.getCount()));
        }
    }

    private void sample(int index, ItemStack of) {
        if (!of.isEmpty() && !Keys.in(player.level().registryAccess()).fitsSample(of)) return;
        // A machine's circuit is never used up, so a recipe with one says that it comes back.
        if (draft.processing() && index < INPUTS && !of.isEmpty() && Platform.GET.settings().number(of) > 0) Ghost.set(of, Ghost.of(of).kept(true));
        ghosts.setItem(index, of);
    }

    /** A fluid or chemical in a processing recipe. A recipe names either by its id alone, so the sample does too. */
    private ItemStack fluidSample(ResKey key, long mb) {
        boolean gas = key.kind() == ResKey.Kind.GAS;
        ItemStack shown = Keys.in(player.level().registryAccess()).shown(gas ? key : ResKey.fluid(key.id()));
        if (shown.isEmpty()) return ItemStack.EMPTY;
        if (gas) Ghost.set(shown = shown.copyWithCount(1), new Ghost(key.id(), mb, false, List.of(), true));
        else Ghost.setAmount(shown, mb);
        return shown;
    }

    /** A new amount for a filled sample of a processing recipe. */
    private void amount(int index, long to) {
        if (!pattern() || !allows(Right.CRAFT) || !draft.processing() || index < 0 || index >= Draft.PLACES || ghosts.getItem(index).isEmpty()) return;
        ItemStack sample = ghosts.getItem(index).copy();
        Ghost.setAmount(sample, Maths.clamp(to, 1, Ghost.MOST));
        ghosts.setItem(index, sample);
    }

    /** A click on an entry of the list, or on the empty part of the grid when {@code key} is null. */
    private void click(ServerPlayer p, @Nullable ResKey key, boolean right, boolean shift) {
        Network n = network();
        if (n == null) return;
        ItemStack carried = getCarried();
        if (carried.isEmpty()) {
            if (key != null && key.kind() == ResKey.Kind.ITEM && allows(Right.TAKE)) take(n, key, right, shift);
        } else if (key != null && key.kind() == ResKey.Kind.FLUID && !right) {
            Fluid fluid = Keys.fluid(key);
            DataComponentPatch patch = Keys.in(p.level().registryAccess()).patch(key);
            if (fluid == null || patch == null) return;
            // A container that could take this fluid is never stored in its place.
            if (Platform.GET.fill(carried.copyWithCount(1), fluid, patch, Integer.MAX_VALUE) != null) fill(n, key, fluid, patch);
            else if (!empty(n)) store(n, carried.getCount());
        } else if (!right) {
            store(n, carried.getCount());
        } else if (!empty(n)) {
            store(n, 1);
        }
    }

    private void take(Network n, ResKey key, boolean half, boolean toInventory) {
        ItemStack one = Keys.in(player.level().registryAccess()).stack(key, 1);
        if (one.isEmpty()) one = UnknownItem.of(key);
        long most = Math.min(n.count(key), one.getMaxStackSize());
        int want = (int) (half ? (most + 1) / 2 : most);
        if (toInventory) want = Math.min(want, room(one));
        if (want <= 0) return;
        int got = (int) n.extract(null, 0, key, want, true);
        if (got <= 0) return;
        if (toInventory) inventory.placeItemBackInInventory(one.copyWithCount(got));
        else setCarried(one.copyWithCount(got));
    }

    /** Moves what fits into the inventory. The rest stays on the stack, also in creative mode, which would discard it. */
    private void give(ItemStack stack) {
        int fits = Math.min(stack.getCount(), room(stack));
        if (fits > 0) inventory.add(stack.split(fits));
    }

    private int room(ItemStack of) {
        int room = 0;
        for (ItemStack s : inventory.items) {
            if (s.isEmpty()) room += of.getMaxStackSize();
            else if (ItemStack.isSameItemSameTags(s, of)) room += s.getMaxStackSize() - s.getCount();
        }
        return room;
    }

    /** Stores as much of {@code amount} of the stack as fits, and shrinks the stack by that. */
    private void insert(Network n, ItemStack stack, int amount) {
        ResKey key = Keys.in(player.level().registryAccess()).of(stack);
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
        var held = Platform.GET.drain(getCarried().copyWithCount(1));
        if (held == null) return false;
        ResKey key = Keys.in(player.level().registryAccess()).of(held.fluid(), held.patch());
        if (key != null && allows(Right.INSERT) && n.insertWhole(key, held.amount())) swap(held.left());
        return true;
    }

    /** Fills one held container with what is stored. A container that cannot be filled as far as it takes stays as it was. */
    private void fill(Network n, ResKey key, Fluid fluid, DataComponentPatch patch) {
        if (!allows(Right.TAKE)) return;
        var filled = Platform.GET.fill(getCarried().copyWithCount(1), fluid, patch, n.count(key));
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
            inventory.placeItemBackInInventory(into);
        }
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (!(player instanceof ServerPlayer)) return ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (!slot.hasItem() || slot.container != inventory && !slot.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem().copy();
        Network n = network();
        if (slot.container == inventory) {
            if (stack.is(Terminals.VIEW_CARD.get())) toCards(stack);
            if (pattern() && stack.is(RecipeStick.ITEM.get())) toSticks(stack);
            if (!stack.isEmpty() && n != null) insert(n, stack, stack.getCount());
        } else {
            if (n != null && crafting() && index >= FIRST_GRID && index < RESULT) insert(n, stack, stack.getCount());
            give(stack);
        }
        if (stack.getCount() != slot.getItem().getCount()) slot.setByPlayer(stack);
        // Everything that can move has moved, so there is nothing for the game to repeat.
        return ItemStack.EMPTY;
    }

    private void toCards(ItemStack stack) {
        for (int i = 0; i < CARDS && !stack.isEmpty(); i++) {
            Slot s = slots.get(i);
            if (!s.hasItem() && s.mayPlace(stack)) s.setByPlayer(stack.split(1));
        }
    }

    private void toSticks(ItemStack stack) {
        Slot into = slots.get(blank(stack) ? STICK : WRITTEN);
        ItemStack there = into.getItem();
        if (!into.mayPlace(stack) || !there.isEmpty() && !ItemStack.isSameItemSameTags(there, stack)) return;
        int fits = Math.min(stack.getCount(), into.getMaxStackSize(stack) - there.getCount());
        if (fits > 0) into.setByPlayer(stack.split(fits).copyWithCount(there.getCount() + fits));
    }

    // ------------------------------------------------------------------ the grid
    private void preview(ServerPlayer p) {
        Container from = pattern() ? ghosts : grid;
        List<ItemStack> now = copies(from, 0, from == ghosts ? Draft.PLACES : GRID);
        if (same(now, seenGrid)) return;
        seenGrid = now;
        GridCraft craft = lastCraft = GridCraft.of(p.serverLevel(), from, lastCraft);
        result.setItem(0, craft == null ? ItemStack.EMPTY : craft.result());
    }

    /** One click on the result: one craft onto the cursor, or with shift up to a stack into the inventory. */
    private void craft(ServerPlayer p, ClickType input) {
        Network n = network();
        if (n == null || !crafting() || !allows(Right.TAKE) || input != ClickType.PICKUP && input != ClickType.QUICK_MOVE) return;
        ItemStack first = ItemStack.EMPTY;
        int made = 0;
        do {
            GridCraft craft = lastCraft = GridCraft.of(p.serverLevel(), grid, lastCraft);
            if (craft == null) break;
            ItemStack out = craft.result();
            if (first.isEmpty()) first = out.copy();
            else if (!ItemStack.isSameItemSameTags(first, out)) break;
            ItemStack held = getCarried();
            if (input == ClickType.PICKUP) {
                if (!held.isEmpty() && (!ItemStack.isSameItemSameTags(held, out) || held.getCount() + out.getCount() > held.getMaxStackSize())) break;
            } else if (made + out.getCount() > out.getMaxStackSize() || room(out) < out.getCount()) {
                break;
            }
            made += out.getCount();
            out.onCraftedBy(p.level(), p, out.getCount());
            for (int i = 0; i < GRID; i++) {
                ItemStack used = grid.getItem(i).copyWithCount(1);
                if (!used.isEmpty()) Hooks.CRAFTED.forEach(hook -> hook.accept(p, used));
            }
            use(n, craft);
            if (input == ClickType.QUICK_MOVE) inventory.placeItemBackInInventory(out);
            else setCarried(out.copyWithCount(getCarried().getCount() + out.getCount()));
        } while (input == ClickType.QUICK_MOVE);
        preview(p);
    }

    /** Takes one of each ingredient, refills the grid from the network and puts back what the recipe leaves. */
    private void use(Network n, GridCraft craft) {
        List<ItemStack> left = craft.remainders();
        Keys keys = Keys.in(player.level().registryAccess());
        for (int i = 0; i < GRID; i++) {
            ItemStack cell = grid.getItem(i).copy(), remainder = left.get(i).copy();
            if (cell.isEmpty()) continue;
            ResKey key = keys.of(cell);
            // A tool that comes back worn is not replaced from storage.
            boolean comesBack = ItemStack.isSameItem(cell, remainder);
            cell.shrink(1);
            if (!comesBack && key != null && n.extract(null, 0, key, 1, true) == 1) {
                if (cell.isEmpty()) cell = keys.stack(key, 1);
                else cell.grow(1);
            }
            if (!remainder.isEmpty()) {
                if (cell.isEmpty()) {
                    cell = remainder;
                } else if (ItemStack.isSameItemSameTags(cell, remainder) && cell.getCount() + remainder.getCount() <= cell.getMaxStackSize()) {
                    cell.grow(remainder.getCount());
                } else {
                    insert(n, remainder, remainder.getCount());
                    if (!remainder.isEmpty()) inventory.placeItemBackInInventory(remainder);
                }
            }
            grid.setItem(i, cell);
        }
    }

    /** Empties the grid into the network, or into the inventory. What does not fit stays. */
    private void clearGrid(boolean toNetwork) {
        Network n = network();
        if (!crafting() || n == null || !allows(toNetwork ? Right.INSERT : Right.TAKE)) return;
        for (int i = 0; i < GRID; i++) {
            ItemStack stack = grid.getItem(i).copy();
            if (stack.isEmpty()) continue;
            if (toNetwork) insert(n, stack, stack.getCount());
            else give(stack);
            grid.setItem(i, stack);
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
        Keys keys = Keys.in(player.level().registryAccess());
        for (int round = 0; round < (stacks ? 64 : 1); round++) {
            for (int i = 0; i < Math.min(GRID, cells.size()); i++) {
                ItemStack cell = grid.getItem(i);
                if (cell.getCount() != round || round > 0 && round >= cell.getMaxStackSize()) continue;
                for (ResKey key : cells.get(i)) {
                    if (!cell.isEmpty() && !key.equals(keys.of(cell))) continue;
                    ItemStack one = keys.stack(key, 1);
                    if (one.isEmpty() || !fromInventory(one) && n.extract(null, 0, key, 1, true) != 1) continue;
                    grid.setItem(i, one.copyWithCount(round + 1));
                    break;
                }
            }
        }
    }

    private boolean fromInventory(ItemStack one) {
        for (ItemStack s : inventory.items) {
            if (ItemStack.isSameItemSameTags(s, one) && (access == null || !access.isOpener(s))) {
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
    private void writeFile(ServerPlayer p) {
        if (!pattern() || !allows(Right.CRAFT)) return;
        if (draft.processing() && draft.maker().isBlank()) { note("no_maker"); return; }
        Recipe recipe = draft.processing()
                ? RecipeWriter.processing(p.serverLevel(), copies(ghosts, 0, INPUTS), copies(ghosts, INPUTS, OUTPUTS), draft.maker())
                : RecipeWriter.crafting(p.serverLevel(), ghosts);
        if (recipe == null) { note("no_recipe"); return; }
        ItemStack written = RecipeStick.write(recipe);
        if (!draft.file().isEmpty()) written.set(RecipeStick.FILE.get(), draft.file());
        written.set(RecipeStick.LAYOUT.get(), ItemContainerContents.fromItems(copies(ghosts, 0, draft.processing() ? Draft.PLACES : GRID)));
        note("saved");
        saved = RecipeStick.file(written);
        if (draft.to() != Draft.To.STICK && !onDrives(p, written)) note("no_room");
        if (draft.to() != Draft.To.DRIVES && !onStick(written)) note("no_stick");
    }

    private void note(String what) { note = what; }

    private boolean onDrives(ServerPlayer p, ItemStack written) {
        Network n = network();
        return n != null && allows(Right.INSERT) && RecipeFiles.save(n, p.level().registryAccess(), written);
    }

    private boolean onStick(ItemStack written) {
        ItemStack blank = grid.getItem(TerminalAccess.STICK);
        boolean again = !grid.getItem(TerminalAccess.WRITTEN).isEmpty();
        if (!again && !blank(blank)) return false;
        seenStick = written.copy();
        if (!again) grid.setItem(TerminalAccess.STICK, blank.copyWithCount(blank.getCount() - 1));
        grid.setItem(TerminalAccess.WRITTEN, written);
        return true;
    }

    /** Opens the file on a stick that the player has just put in, so that it can be changed. */
    private void openStick() {
        ItemStack now = grid.getItem(TerminalAccess.WRITTEN);
        if (ItemStack.matches(now, seenStick)) return;
        seenStick = now.copy();
        load(now);
    }

    private void load(ItemStack stick) {
        Recipe recipe = RecipeStick.read(stick);
        ItemContainerContents layout = stick.get(RecipeStick.LAYOUT.get());
        if (recipe == null || layout == null) return;
        draft.clear();
        draft.processing(!recipe.fabricated());
        draft.maker(recipe.maker());
        draft.file(stick.getOrDefault(RecipeStick.FILE.get(), ""));
        draft.open(layout);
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
        Keys keys = Keys.in(player.level().registryAccess());
        draft.clear();
        draft.processing(false);
        for (int i = 0; i < Math.min(GRID, cells.size()); i++) {
            List<ResKey> options = cells.get(i);
            if (options.isEmpty()) continue;
            ResKey key = options.stream().filter(k -> n != null && n.count(k) > 0).findFirst().orElse(options.get(0));
            sample(i, keys.stack(key, 1));
        }
    }

    private String suggested() {
        ItemStack made = draft.processing() ? draft.made() : result.getItem(0);
        ResKey key = RecipeWriter.key(Keys.in(player.level().registryAccess()), made);
        return key == null ? "" : RecipeStick.named(key);
    }

    // ------------------------------------------------------------------ craft requests
    private void ask(ResKey key, long amount) {
        Network n = network();
        if (n == null || amount <= 0) return;
        if (!allows(Right.CRAFT) || !n.networks.craft().craftable(n).contains(key)) {
            if (player instanceof ServerPlayer p) Sounds.tell(p, Sounds.BOOP);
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
        planFailed = !n.networks.craft().mayPlan(player);
        pending = planFailed ? null : n.networks.craft().plan(n, asked, askedAmount);
    }

    private void finishPlanning(ServerPlayer to) {
        if (pending == null || !pending.isDone()) return;
        // The runner has logged a failed plan; the screen is told, so that it does not wait for ever.
        planFailed = pending.isCompletedExceptionally() || pending.isCancelled();
        plan = planFailed ? null : pending.join();
        pending = null;
        // A plan made again after a refused order has had its answer.
        if (!stockChanged && (plan == null || !plan.canStart())) Sounds.tell(to, Sounds.BOOP);
        syncSoon();
    }

    private void start(ServerPlayer p) {
        Network n = network();
        if (n == null || plan == null) return;
        if (!plan.canStart() || !allows(Right.CRAFT)) {
            Sounds.tell(p, Sounds.BOOP);
            return;
        }
        NetDevice at = access.device();
        Job job = n.networks.craft().start(n, plan, at == null ? n.id : at.id());
        if (job == null) {
            Sounds.tell(p, Sounds.BOOP);
            stockChanged = true;
            replan(n);
        } else {
            Sounds.tell(p, Sounds.BEEP);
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
    @Override protected void action(ServerPlayer p, int action, RegistryFriendlyByteBuf buf) {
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
                if (row != null && row.drives() && allows(Right.CRAFT) && allows(Right.TAKE)) RecipeFiles.delete(network(), Keys.in(p.level().registryAccess()).of(row.stack()));
            }
            case WHERE -> placesOf = buf.readVarInt() - 1;
            case AMOUNT -> amount(buf.readVarInt(), buf.readVarLong());
            case SCALE -> {
                int by = buf.readVarInt();
                boolean divide = buf.readBoolean();
                if (pattern() && allows(Right.CRAFT)) draft.scale(by, divide);
            }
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
                Keys keys = Keys.in(p.level().registryAccess());
                draft.clear();
                draft.processing(true);
                for (int i = 0; i < Draft.PLACES; i++) {
                    if (!buf.readBoolean()) continue;
                    ResKey key = TerminalWire.readKey(buf);
                    long count = buf.readVarLong();
                    List<String> options = new ArrayList<>();
                    for (int j = 0, n = Math.min(64, buf.readVarInt()); j < n; j++) options.add(TerminalWire.readKey(buf).id());
                    if (key.kind() != ResKey.Kind.ITEM) {
                        // The client names the amount, so it is held to what a card may move.
                        if (count > 0) ghosts.setItem(i, fluidSample(key, Math.min(count, CardSettings.MOST_AMOUNT)));
                        continue;
                    }
                    ItemStack one = keys.stack(key, 1);
                    if (one.isEmpty()) continue;
                    Ghost.set(one, new Ghost("", 0, false, options, ""));
                    Ghost.setAmount(one, Maths.clamp(count, 1, Ghost.MOST));
                    sample(i, one);
                }
            }
            default -> {}
        }
        syncSoon();
    }

    // ------------------------------------------------------------------ amounts, on the client
    /** Which sample of the recipe a slot shows, counting the inputs and then the outputs. */
    public int sampleIndex(Slot slot) { return slot.getContainerSlot(); }
    /** Asks for a sample to stand for this many items, or thousandths of a bucket. */
    public void requestAmount(int index, long amount) {
        send(AMOUNT, buf -> {
            buf.writeVarInt(index);
            buf.writeVarLong(amount);
        });
    }

    /** Asks for all amounts of the recipe to be made this many times larger, or smaller. */
    public void requestScale(int by, boolean divide) {
        send(SCALE, buf -> {
            buf.writeVarInt(by);
            buf.writeBoolean(divide);
        });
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

    /** Asks for a processing recipe to be set, with as many inputs and outputs as there is room for. */
    public void requestProcessing(List<Sample> inputs, List<Sample> outputs) {
        byte[] body = processing(player.level().registryAccess(), inputs, outputs);
        if (body != null) send(FILL_PROCESSING, buf -> buf.writeBytes(body));
    }

    /** Room for the numbers of the menu and of the action in front of a request. */
    private static final int HEAD = 10;

    /** Whether a recipe is small enough to be asked for, at the least without the other items that will do. */
    public static boolean fits(RegistryAccess registries, List<Sample> inputs, List<Sample> outputs) { return processing(registries, inputs, outputs, 0) != null; }

    /**
     * What is sent to ask for a processing recipe. The server refuses a message that is too large, so all samples alike lose
     * some of the other items that will do, until it fits. Null if it does not fit without any of them.
     */
    public static byte @Nullable [] processing(RegistryAccess registries, List<Sample> inputs, List<Sample> outputs) {
        for (int others = 64; others >= 0; others--) {
            byte[] body = processing(registries, inputs, outputs, others);
            if (body != null) return body;
        }
        return null;
    }

    private static byte @Nullable [] processing(RegistryAccess registries, List<Sample> inputs, List<Sample> outputs, int most) {
        byte[] body = Packets.pack(registries, buf -> {
            for (int i = 0; i < Draft.PLACES; i++) {
                List<Sample> side = i < INPUTS ? inputs : outputs;
                int at = i < INPUTS ? i : i - INPUTS;
                buf.writeBoolean(at < side.size());
                if (at >= side.size()) continue;
                Sample s = side.get(at);
                TerminalWire.writeKey(buf, s.key());
                buf.writeVarLong(s.amount());
                List<ResKey> others = s.options().stream().filter(k -> !k.equals(s.key()) && k.kind() == ResKey.Kind.ITEM).limit(most).toList();
                buf.writeVarInt(others.size());
                others.forEach(k -> TerminalWire.writeKey(buf, k));
            }
        });
        return body.length <= Packets.ToServer.LIMIT - HEAD ? body : null;
    }

    // ------------------------------------------------------------------ what both sides see
    @Override protected void write(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(draft.processing());
        buf.writeUtf(draft.maker());
        buf.writeUtf(draft.file());
        buf.writeUtf(suggested());
        buf.writeEnum(draft.to());
        buf.writeVarInt(draft.cleared());
        buf.writeUtf(note);
        buf.writeUtf(down);
        buf.writeUtf(saved);
        FileRow.write(buf, files);
        buf.writeVarInt(placesOf + 1);
        buf.writeVarInt(places.size());
        for (Place at : places) {
            GameCodecs.TEXT_STREAM.encode(buf, at.name());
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
        cleared = buf.readVarInt();
        note = buf.readUtf();
        down = buf.readUtf();
        saved = buf.readUtf();
        files = FileRow.read(buf);
        placesOf = buf.readVarInt() - 1;
        List<Place> found = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) found.add(new Place(GameCodecs.TEXT_STREAM.decode(buf), buf.readVarLong()));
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
    /** Client side: how often the recipe was cleared, also to open another one. */
    public int cleared() { return cleared; }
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
