package dev.siliconics.client.terminal;

import dev.siliconics.core.Maths;
import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Keys;
import dev.siliconics.Shortcut;
import dev.siliconics.Text;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.client.KeyBinds;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.terminal.Browse;
import dev.siliconics.core.terminal.Mirror;
import dev.siliconics.mc.CharacterEvent;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.mc.MouseButtonEvent;
import dev.siliconics.menu.Layout;
import dev.siliconics.terminal.Draft;
import dev.siliconics.terminal.FileRow;
import dev.siliconics.terminal.Ghost;
import dev.siliconics.terminal.PlanView;
import dev.siliconics.terminal.TerminalAccess;
import dev.siliconics.terminal.TerminalKind;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.TerminalPrefs;
import dev.siliconics.terminal.TerminalStatus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** The terminal: a tall grid of everything stored, the crafting grid below it, and boxes over it for craft requests, jobs and files. */
final class TerminalScreen extends SyncedScreen<TerminalMenu> implements KeyBinds.Shortcuts {
    private enum Page { GRID, AMOUNT, PLAN, JOBS, FILES, SCALE }

    private static final int COLUMNS = TerminalMenu.COLUMNS, LEFT = TerminalMenu.LEFT, TOP = TerminalMenu.GRID_TOP, CELL = Layout.SLOT, WIDE = TerminalMenu.WIDTH - 2 * LEFT;
    private static final int BAR = TerminalMenu.BAR, BAR_WIDE = TerminalMenu.BAR_WIDE, THUMB = 16;
    /** The rows of the boxes: a plan has one line in each, the files have two. */
    private static final int PLAN_ROW = Layout.SLOT, FILE_ROW = 24, SIDE_BUTTON = 60;
    /** What of a box is not its list, and how much of the window stays in view over and under the largest one. A box with a list is that much wider than the window. */
    private static final int BOX_REST = Layout.TOP + Layout.GAP + Layout.BUTTON + Layout.MARGIN, BOX_ROUND = 10;
    /** What of the plan's box is not a row: the names of the columns and the line under the list. */
    private static final int PLAN_REST = Layout.LINE + Layout.GAP + Layout.STATUS;
    /** The scroll bar of a long recipe, under the button that clears it. */
    private static final int RECIPE_BAR = TerminalMenu.CLEAR_X + (Layout.ICON - BAR_WIDE) / 2, RECIPE_BAR_HIGH = 2 * CELL;
    /** The boxes that set an amount and that scale a recipe: a thing, a number and two rows of buttons. */
    private static final int AMOUNT_WIDE = 190, AMOUNT_HIGH = Layout.SLOT + 3 * Layout.GAP + 3 * Layout.BUTTON + Layout.SPLIT;
    private static final int[] STEPS = {1, 10, 100, 1_000};
    /** Kept while the game runs, so a search survives closing the screen. */
    private static String query = "";

    private final Inventory inventory;
    private final Pane pane = new Pane();
    private final Map<ResKey, Entries.Entry> cache = new HashMap<>();
    private List<Entries.Entry> shown = List.of();
    private long seenVersion = -1;
    private String seenSettings = "", seenViewer = "";
    private TextField search, maker, file;
    private int scroll, hovered = -1;
    /** Whether the bar of the recipe was taken hold of, and what the menu last said of recipes cleared. */
    private boolean recipeHeld;
    private int seenCleared;

    private Page page = Page.GRID;
    private Mirror.Entry wanted;
    private long amount = 1;
    private boolean freshAmount = true, started;
    /** The sample whose amount the amount page sets, or -1 while it asks how much to craft. */
    private int sampleAt = -1;
    /** The amount last sent with the wheel, on which the next notch builds while the server's answer is on its way. */
    private int wheelAt = -1;
    private long wheelAmount, wheelTime;
    private int pageScroll, boxHigh;
    /** The file whose delete button was pressed once. */
    private String sure = "";
    /** Where the pointer was at the last frame, for a key that acts on what it points at. */
    private double pointerX, pointerY;
    /** The mouse button that was one of our keys, whose release the game must not see either. */
    private int usedButton = -1;
    /** The key that was one of ours and is still down. */
    private int usedKey = -1;
    /** Whether the letter of a key of ours is still to come, so that it does not end up in the box the key moved to. */
    private boolean eatLetter;

    TerminalScreen(TerminalMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, TerminalMenu.WIDTH, menu.height());
        this.inventory = inventory;
        seenCleared = menu.cleared();
    }

    /** Rows that the player's choice gives in a window of the present height. */
    static int rows(TerminalKind kind) {
        int room = (Minecraft.getInstance().getWindow().getGuiScaledHeight() - Layout.height(Layout.playerY(TOP + Layout.GAP + kind.height)) - 8) / CELL;
        int most = Math.max(2, room), height = TerminalPrefs.HEIGHT.get().intValue();
        return height == 0 ? Math.min(3, most) : height == 1 ? Math.min(6, most) : most;
    }

    @Override protected Component heading() { return Text.of(switch (menu.kind) { case PLAIN -> "terminal.title"; case CRAFTING -> "terminal.crafting"; case PATTERN -> "terminal.pattern"; }); }

    // ------------------------------------------------------------------ parts
    @Override protected void build() {
        search = field(LEFT, Layout.TOP, WIDE, Text.of("terminal.search"));
        search.setMaxLength(100);
        search.setHint(Text.of("terminal.search"));
        search.setValue(query);
        search.setResponder(text -> {
            query = text;
            scroll = 0;
            if (syncing()) {
                seenViewer = text;
                RecipeViewer.Slot.current.search(text);
            }
        });

        side(0, () -> "icon_sort_" + order().name().toLowerCase(Locale.ROOT), "terminal.sort." + order().name().toLowerCase(Locale.ROOT),
                () -> cycle(TerminalPrefs.SORT, 3));
        side(1, () -> TerminalPrefs.DESCENDING.get() > 0 ? "icon_descending" : "icon_ascending", "terminal.direction", () -> cycle(TerminalPrefs.DESCENDING, 2));
        side(2, () -> "icon_view_" + view().name().toLowerCase(Locale.ROOT), "terminal.view", () -> cycle(TerminalPrefs.VIEW, 3))
                .tip(() -> List.of(Text.of("terminal.view." + view().name().toLowerCase(Locale.ROOT))));
        side(3, () -> "icon_height_" + new String[] {"short", "tall", "full"}[TerminalPrefs.HEIGHT.get().intValue()], "terminal.height",
                () -> cycle(TerminalPrefs.HEIGHT, 3));
        side(4, () -> "icon_jobs", "terminal.jobs", this::openJobs);
        side(5, () -> "icon_files", "terminal.files", this::openFiles);
        if (RecipeViewer.Slot.current != null) {
            String viewer = RecipeViewer.Slot.current.name();
            button(-22, Layout.TOP + 6 * 24, 24, Layout.TAB, Component.literal(viewer), () -> TerminalPrefs.JEI_SYNC.set(!TerminalPrefs.JEI_SYNC.get()))
                    .tab().on(TerminalPrefs.JEI_SYNC::get).tip(() -> List.of(Text.of(TerminalPrefs.JEI_SYNC.get() ? "terminal.jei.on" : "terminal.jei.off", viewer)));
        }

        light(Text.of("light.disk"), this::disk, () -> List.of(status().capacityKb() == 0 ? Text.of("terminal.disk.none") : Text.of("terminal.disk", Text.size(status().usedKb()), Text.size(status().capacityKb()))));
        light(Text.of("light.mem"), this::mem, () -> List.of(Text.of("terminal.mem", Text.size(status().ramNeedMb() * 1_000), Text.size(status().ramMb() * 1_000))));
        light(Text.of("light.network"), this::net, () -> List.of(Text.of("terminal.speed", Text.percent(status().speed())), Text.of("terminal.devices", Text.count(status().devices()))));
        light(Text.of("light.raid"), this::raid, () -> List.of(raidText()));

        if (menu.kind == TerminalKind.CRAFTING) buildGrid(menu.bottom());
        else if (menu.kind == TerminalKind.PATTERN) buildDraft(menu.bottom());
    }

    private void buildGrid(int b) {
        button(TerminalMenu.CLEAR_X, b, Layout.ICON, Layout.ICON, Text.of("terminal.clear_network"), () -> menu.send(TerminalMenu.CLEAR_NETWORK))
                .icon(() -> "icon_clear_network").tip(() -> List.of(Text.of("terminal.clear_network")));
        button(TerminalMenu.CLEAR_X, b + Layout.ICON + Layout.SPLIT, Layout.ICON, Layout.ICON, Text.of("terminal.clear_inventory"), () -> menu.send(TerminalMenu.CLEAR_INVENTORY))
                .icon(() -> "icon_clear_inventory").tip(() -> List.of(Text.of("terminal.clear_inventory")));
    }

    /** The lower part of a pattern terminal: the samples, the sticks and the name of the file. */
    private void buildDraft(int b) {
        int x = TerminalMenu.STICKS_X, w = TerminalMenu.CARDS_X - Layout.GAP - x, y = b + Layout.SLOT + Layout.GAP, step = Layout.BUTTON + Layout.SPLIT, name = b + kindFoot();
        button(TerminalMenu.CLEAR_X, b, Layout.ICON, Layout.ICON, Text.of("terminal.clear_draft"), () -> menu.send(TerminalMenu.CLEAR_DRAFT))
                .icon(() -> "icon_clear_inventory").tip(() -> List.of(Text.of("terminal.clear_draft")));
        button(x, y, w, Layout.BUTTON, Text.of("terminal.write"), () -> menu.send(TerminalMenu.WRITE_STICK)).tip(() -> List.of(Text.of("terminal.write.tip")));
        button(x, y + step, w, Layout.BUTTON, Text.of("terminal.mode.craft"), () -> menu.send(TerminalMenu.MODE, buf -> buf.writeBoolean(!menu.draft().processing())))
                .label(() -> Text.of(menu.draft().processing() ? "terminal.mode.process" : "terminal.mode.craft")).tip(() -> List.of(Text.of("terminal.mode.tip")));
        button(x, y + 2 * step, w, Layout.BUTTON, Text.of("terminal.to.stick"), () -> menu.send(TerminalMenu.TO, buf -> buf.writeVarInt((menu.draft().to().ordinal() + 1) % Draft.To.values().length)))
                .label(() -> Text.of("terminal.to." + menu.draft().to().name().toLowerCase(Locale.ROOT))).tip(() -> List.of(Text.of("terminal.to.tip")));
        int scale = x + Layout.SLOT + Layout.SPLIT;
        button(scale, b + Layout.SPLIT, x + w - Layout.SLOT - Layout.SPLIT - scale, Layout.BUTTON, Text.of("terminal.scale"), this::openScale)
                .shown(() -> menu.draft().processing()).usable(this::mayScale).tip(() -> List.of(Text.of("terminal.scale.tip")));
        file = field(LEFT, name, endingX() - 1 - LEFT, Text.of("terminal.file"));
        file.setMaxLength(32);
        file.setValue(menu.draft().file());
        file.setResponder(text -> {
            if (!text.equals(menu.draft().file())) menu.send(TerminalMenu.FILE, buf -> buf.writeUtf(text, 64));
        });
        maker = field(x, name, LEFT + WIDE - x, Text.of("terminal.maker"));
        maker.setMaxLength(32);
        maker.setHint(Text.of("terminal.maker"));
        maker.setValue(menu.draft().maker());
        maker.visible = menu.draft().processing();
        maker.setResponder(text -> {
            if (!text.equals(menu.draft().maker())) menu.send(TerminalMenu.MAKER, buf -> buf.writeUtf(text, 32));
        });
    }
    /** Where the row with the name of the file starts under the samples. */
    private int kindFoot() { return menu.kind.height - Layout.BUTTON; }
    private int endingX() { return TerminalMenu.STICKS_X - Layout.GAP - font.width(RecipeStick.ENDING); }

    private dev.siliconics.client.ui.UiButton side(int row, java.util.function.Supplier<String> icon, String key, Runnable press) {
        return button(-22, Layout.TOP + row * 24, 24, Layout.TAB, Text.of(key), press).tab().icon(icon).tip(() -> List.of(Text.of(key)));
    }

    private static void cycle(dev.siliconics.Config.Option<Double> option, int choices) { option.set((double) ((option.get().intValue() + 1) % choices)); }
    private static Browse.Order order() { return Browse.Order.values()[TerminalPrefs.SORT.get().intValue()]; }
    @Override protected List<Component> emptySlot(Slot slot) { return slot.index < TerminalAccess.CARDS ? List.of(Text.of("fits.view_card")) : List.of(); }
    private static Browse.View view() { return Browse.View.values()[TerminalPrefs.VIEW.get().intValue()]; }
    private static boolean syncing() { return RecipeViewer.Slot.current != null && TerminalPrefs.JEI_SYNC.get(); }

    private TerminalStatus status() { return menu.status(); }
    private Theme.Level disk() { return level(status().usedKb(), status().capacityKb(), 0.85, 0.99); }
    private Theme.Level mem() { return level(status().ramNeedMb(), status().ramMb(), 0.8, 1); }
    private Theme.Level level(double used, double of, double warn, double bad) {
        if (!status().on()) return Theme.Level.OFF;
        return of <= 0 || used > of * bad ? Theme.Level.BAD : used > of * warn ? Theme.Level.WARN : Theme.Level.OK;
    }
    private Theme.Level net() { return !status().on() ? Theme.Level.OFF : status().speed() < 0.5 ? Theme.Level.BAD : status().speed() < 1 ? Theme.Level.WARN : Theme.Level.OK; }
    private Theme.Level raid() {
        return switch (status().raid()) {
            case NONE -> Theme.Level.OFF;
            case HEALTHY -> Theme.Level.OK;
            case DEGRADED -> Theme.Level.WARN;
            case OFFLINE -> Theme.Level.BAD;
        };
    }
    private Component raidText() { return Text.of("terminal.raid." + status().raid().name().toLowerCase(Locale.ROOT), status().arrays()); }

    // ------------------------------------------------------------------ the list
    @Override protected void containerTick() {
        super.containerTick();
        if (menu.rows() != rows(menu.kind)) {
            menu.relayout(rows(menu.kind), menu.recipeRow());
            minecraft.setScreen(new TerminalScreen(menu, inventory, title));
            return;
        }
        if (maker != null) {
            maker.visible = menu.draft().processing();
            if (!maker.isFocused() && !maker.getValue().equals(menu.draft().maker())) maker.setValue(menu.draft().maker());
            if (!file.isFocused() && !file.getValue().equals(menu.draft().file())) file.setValue(menu.draft().file());
            file.setHint(Component.literal(menu.suggestedFile()));
        }
        if (menu.cleared() != seenCleared || !menu.draft().processing()) scrollRecipe(0);
        seenCleared = menu.cleared();
        if (syncing()) {
            String theirs = RecipeViewer.Slot.current.search();
            if (!theirs.equals(seenViewer) && !search.isFocused()) {
                seenViewer = theirs;
                search.setValue(theirs);
            }
        }
        if (page == Page.AMOUNT && sampleAt >= 0 && (!menu.draft().processing() || sampled().isEmpty())) page = Page.GRID;
        if (page == Page.SCALE && !mayScale()) page = Page.GRID;
        // The plan page closes itself once the server has started the job.
        if (page == Page.PLAN && started && !menu.planning() && !menu.planFailed() && menu.planView() == null && !menu.stockChanged()) page = Page.GRID;
    }

    private void refresh() {
        String settings = query + "|" + TerminalPrefs.SORT.get() + TerminalPrefs.DESCENDING.get() + TerminalPrefs.VIEW.get();
        if (menu.mirror.version() == seenVersion && settings.equals(seenSettings)) return;
        seenVersion = menu.mirror.version();
        seenSettings = settings;
        Map<ResKey, Entries.Entry> old = new HashMap<>(cache);
        cache.clear();
        for (Mirror.Entry e : menu.mirror.entries()) {
            Entries.Entry known = old.get(e.key());
            cache.put(e.key(), known != null && known.mirrored.equals(e) ? known : new Entries.Entry(e));
        }
        shown = Browse.arrange(cache.values(), view(), order(), TerminalPrefs.DESCENDING.get() > 0, Browse.search(query));
    }

    private int maxScroll() { return Math.max(0, (shown.size() + COLUMNS - 1) / COLUMNS - menu.rows()); }

    /** The cell under the pointer, or -1. */
    private int cell(double x, double y) {
        if (x < LEFT || x >= LEFT + COLUMNS * CELL || y < TOP || y >= TOP + menu.rows() * CELL) return -1;
        return (int) (y - TOP) / CELL * COLUMNS + (int) (x - LEFT) / CELL;
    }

    private Entries.Entry at(int cell) {
        int index = scroll * COLUMNS + cell;
        return cell < 0 || index >= shown.size() ? null : shown.get(index);
    }

    // ------------------------------------------------------------------ drawing
    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        refresh();
        scroll = Math.min(scroll, maxScroll());
        for (int i = 0; i < menu.rows() * COLUMNS; i++) Theme.slot(g, LEFT + i % COLUMNS * CELL, TOP + i / COLUMNS * CELL);
        if (!menu.down().isEmpty()) {
            Component why = Text.of("terminal.down." + menu.down());
            note(g, LEFT, TOP, COLUMNS * CELL, font.split(why, COLUMNS * CELL - 2 * Layout.PAD).size(), why, Theme.WARN);
        }
        bar(g, BAR, TOP, menu.rows() * CELL, scroll, maxScroll());
        if (longRecipe()) bar(g, RECIPE_BAR, recipeBarTop(), RECIPE_BAR_HIGH, menu.recipeRow(), TerminalMenu.RECIPE_SCROLL);
        if (menu.kind == TerminalKind.PATTERN && !menu.note().isEmpty()) {
            Theme.text(g, font, Theme.fit(font, Text.of("terminal.note." + menu.note(), menu.saved()), TerminalMenu.STICKS_X - Layout.GAP - Layout.WORDS), Layout.WORDS, menu.bottom() + 3 * CELL + Layout.PAD, menu.note().equals("saved") ? Theme.OK : Theme.WARN);
        }
        if (menu.kind == TerminalKind.PATTERN) Theme.text(g, font, Component.literal(RecipeStick.ENDING), endingX(), menu.bottom() + kindFoot() + 3, Theme.TEXT);
    }

    private static void bar(GuiGraphicsExtractor g, int x, int y, int height, int at, int most) {
        Theme.draw(g, "scrollbar_track", x, y, BAR_WIDE, height);
        Theme.draw(g, most == 0 ? "scrollbar_thumb_disabled" : "scrollbar_thumb", x + 2, y + 2 + (most == 0 ? 0 : (height - 4 - THUMB) * at / most), BAR_WIDE - 4, THUMB);
    }
    /** The step that a bar stands at with the pointer at this height over it. */
    private static int barAt(double y, int height, int most) { return (int) Math.round(Maths.clamp((y - 2 - THUMB / 2) / (height - 4 - THUMB), 0, 1) * most); }

    /** Whether the recipe can have more places than are in view. */
    private boolean longRecipe() { return menu.kind == TerminalKind.PATTERN && menu.draft().processing(); }
    private int recipeBarTop() { return menu.bottom() + CELL; }
    private boolean onRecipeBar(double x, double y) { return longRecipe() && x >= RECIPE_BAR && x < RECIPE_BAR + BAR_WIDE && y >= recipeBarTop() && y < recipeBarTop() + RECIPE_BAR_HIGH; }
    /** Whether the pointer is over the inputs, the outputs or what lies between them. */
    private boolean onRecipe(double x, double y) {
        return longRecipe() && x >= LEFT && x < TerminalMenu.MADE_X + CELL && y >= menu.bottom() && y < menu.bottom() + TerminalMenu.RECIPE_ROWS * CELL;
    }
    private void scrollRecipe(int to) {
        int row = Maths.clamp(to, 0, TerminalMenu.RECIPE_SCROLL);
        if (row == menu.recipeRow()) return;
        menu.relayout(menu.rows(), row);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int cells = menu.rows() * COLUMNS;
        for (int i = 0; i < cells; i++) {
            Entries.Entry e = at(i);
            if (e != null) e.draw(g, font, LEFT + i % COLUMNS * CELL + 1, TOP + i / COLUMNS * CELL + 1);
        }
        // Once for all of them. On 1.21.1 each step lifts what follows, and many would lift it over the tooltip and out of view.
        g.nextStratum();
        if (menu.kind == TerminalKind.PATTERN) marks(g);
        for (int i = 0; i < cells; i++) {
            Entries.Entry e = at(i);
            if (e == null) continue;
            int x = LEFT + i % COLUMNS * CELL + 1, y = TOP + i / COLUMNS * CELL + 1;
            if (e.count() > 0) {
                String count = e.key().kind() == ResKey.Kind.ITEM ? Text.brief(e.count()) : Text.buckets(e.count()) + "B";
                Theme.slotCount(g, font, count, x, y, 0xFFFFFFFF);
                if (e.craftable()) Theme.text(g, font, Component.literal("+"), x, y - 1, Theme.LINK);
            } else {
                Theme.slotCount(g, font, Text.of("terminal.craft_mark").getString(), x, y, Theme.LINK);
            }
        }
    }

    /** The filled sample of a processing recipe under the pointer, or null. */
    private Slot sample(double x, double y) {
        if (menu.kind != TerminalKind.PATTERN || !menu.draft().processing()) return null;
        for (Slot s : menu.slots) if (menu.isSample(s) && s.hasItem() && x >= s.x - 1 && x < s.x + 17 && y >= s.y - 1 && y < s.y + 17) return s;
        return null;
    }

    /** A sample stands for more than a stack can hold, so the game cannot write its number. */
    @Override protected String slotCount(Slot slot, net.minecraft.world.item.ItemStack stack) {
        if (!menu.isSample(slot)) return null;
        boolean fluid = Ghost.of(stack).isFluid();
        long amount = Ghost.amount(stack);
        return fluid || amount > 1 ? Entries.slotAmount(fluid, amount) : "";
    }

    @Override protected boolean boxed() { return page != Page.GRID; }

    @Override protected List<Component> slotLines(Slot slot, net.minecraft.world.item.ItemStack stack) {
        List<Component> lines = new ArrayList<>(super.slotLines(slot, stack));
        if (!menu.isSample(slot) || !menu.draft().processing()) return lines;
        long amount = Ghost.amount(stack);
        lines.add(Text.of("terminal.sample.amount", Ghost.of(stack).isFluid() ? Text.of("tasks.mb", Text.count(amount)) : Text.count(amount)));
        lines.add(Text.of("terminal.sample.change").copy().withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        keyLine(lines, Shortcut.AMOUNT, "terminal.sample.type", net.minecraft.ChatFormatting.DARK_GRAY);
        return lines;
    }

    /** A line that names a key of ours, left out while none is set. */
    private static void keyLine(List<Component> lines, Shortcut shortcut, String key, net.minecraft.ChatFormatting colour) {
        var set = KeyBinds.of(shortcut);
        if (!set.isUnbound()) lines.add(Text.of(key, set.getTranslatedKeyMessage()).copy().withStyle(colour));
    }

    /** An input that comes back after every run has a gold frame. */
    private void marks(GuiGraphicsExtractor g) {
        for (Slot slot : menu.slots) {
            if (!menu.isSample(slot)) continue;
            int x = slot.x, y = slot.y;
            if (Ghost.of(slot.getItem()).kept()) {
                g.fill(x - 1, y - 1, x + 17, y, Theme.GOLD);
                g.fill(x - 1, y + 16, x + 17, y + 17, Theme.GOLD);
                g.fill(x - 1, y, x, y + 16, Theme.GOLD);
                g.fill(x + 16, y, x + 17, y + 16, Theme.GOLD);
            }
        }
    }

    @Override public void render(GuiGraphics gui, int mx, int my, float partialTick) {
        super.render(gui, mx, my, partialTick);
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, mx, my);
        int mouseX = g.mouseX() - leftPos, mouseY = g.mouseY() - topPos;
        pointerX = mouseX;
        pointerY = mouseY;
        if (page == Page.GRID) {
            Entries.Entry e = at(cell(mouseX, mouseY));
            int id = e == null ? -1 : e.mirrored.id();
            if (id != hovered) {
                hovered = id;
                menu.send(TerminalMenu.WHERE, buf -> buf.writeVarInt(id + 1));
            }
            if (e != null && menu.getCarried().isEmpty()) tip(g, tooltip(e));
            return;
        }
        pane.clear();
        boxHigh = BOX_REST + switch (page) {
            case AMOUNT, SCALE -> AMOUNT_HIGH;
            case PLAN -> planned() == null ? Layout.STATUS : PLAN_REST + rows(planned().rows().size(), PLAN_ROW, PLAN_REST);
            case FILES -> menu.files().isEmpty() ? Layout.note(font.split(Text.of("terminal.files.none"), wide() - 2 * Layout.PAD).size()) : rows(menu.files().size(), FILE_ROW, 0);
            default -> menu.jobRows().isEmpty() ? Layout.BUTTON : rows(menu.jobRows().size(), JobTable.ROW, 0);
        };
        startBox(g, boxWide(), boxHigh);
        int x = (int) boxX(g.mouseX()), y = (int) boxY(g.mouseY());
        switch (page) {
            case AMOUNT -> drawAmount(g, x, y);
            case PLAN -> drawPlan(g, x, y);
            case FILES -> drawFiles(g, x, y);
            case SCALE -> drawScale(g, x, y);
            default -> drawJobs(g, x, y);
        }
        endBox(g);
    }

    private int boxWide() { return page == Page.AMOUNT || page == Page.SCALE ? AMOUNT_WIDE : imageWidth + 2 * BOX_ROUND; }
    /** The width of what is in the box. */
    private int wide() { return boxWide() - 2 * LEFT; }
    /** How high a list with this many rows is, or as many of them as fit in the largest box beside {@code rest}. */
    private int rows(int count, int row, int rest) {
        int step = row + Layout.SPLIT, most = (imageHeight - 2 * BOX_ROUND - BOX_REST - rest + Layout.SPLIT) / step;
        return Math.max(1, Math.min(count, most)) * step - Layout.SPLIT;
    }

    private List<Component> tooltip(Entries.Entry e) {
        List<Component> lines = new ArrayList<>(e.lines());
        lines.add(Text.of("terminal.stored", Entries.amount(e.key(), e.count())));
        for (TerminalMenu.Place at : menu.places(e.mirrored.id())) lines.add(Text.of("terminal.place", Entries.amount(e.key(), at.count()), at.name()).copy().withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        if (e.craftable() && e.count() == 0) lines.add(Text.of("terminal.can_craft"));
        else if (e.craftable()) keyLine(lines, Shortcut.CRAFT, "terminal.craft_more", net.minecraft.ChatFormatting.WHITE);
        return lines;
    }

    /** What the amount page is about: the sample as it is now, or the entry to craft. */
    private net.minecraft.world.item.ItemStack sampled() { return menu.getSlot(TerminalMenu.GHOST_INPUT + sampleAt).getItem(); }

    private void openSample(Slot slot) {
        sampleAt = menu.sampleIndex(slot);
        // The inputs and the outputs lie one after the other in the menu as in the recipe.
        amount = Ghost.amount(slot.getItem());
        freshAmount = true;
        page = Page.AMOUNT;
    }

    private void setAmount() {
        menu.requestAmount(sampleAt, amount);
        page = Page.GRID;
    }

    private void confirm() {
        if (sampleAt < 0) askPlan();
        else setAmount();
    }

    private void drawAmount(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int wide = wide();
        boolean sample = sampleAt >= 0;
        Component thing = sample ? Keys.in(minecraft.player.level().registryAccess()).name(sampled()) : Entries.name(wanted.key());
        name(g, sample ? Text.of("terminal.sample.title", thing) : Text.of("craft.amount"));
        int steps = figure(g, thing, sample ? number(sampled(), amount) : Component.literal(Text.count(amount)));
        if (sample) dev.siliconics.client.ui.FluidPicture.item(g, sampled(), LEFT + 1, Layout.TOP + 1);
        else Entries.draw(g, font, wanted.key(), LEFT + 1, Layout.TOP + 1);
        for (int i = 0; i < STEPS.length; i++) {
            int step = STEPS[i];
            pane.button(g, font, Component.literal("+" + Text.count(step)), LEFT + Layout.part(i, STEPS.length, wide), steps, Layout.partWidth(i, STEPS.length, wide), mouseX, mouseY, true, () -> add(step));
            pane.button(g, font, Component.literal("-" + Text.count(step)), LEFT + Layout.part(i, STEPS.length, wide), steps + Layout.BUTTON + Layout.SPLIT, Layout.partWidth(i, STEPS.length, wide), mouseX, mouseY, true, () -> add(-step));
        }
        pane.button(g, font, Text.of("craft.cancel"), LEFT, foot(), SIDE_BUTTON, mouseX, mouseY, true, this::dismiss);
        pane.button(g, font, Text.of(sample ? "terminal.sample.set" : "craft.next"), LEFT + wide - SIDE_BUTTON, foot(), SIDE_BUTTON, mouseX, mouseY, true, this::confirm);
    }

    /** The upper part of a box about one thing: an empty slot for it, its name and a number. Returns where the buttons under it start. */
    private int figure(GuiGraphicsExtractor g, Component thing, Component number) {
        int left = LEFT + Layout.SLOT + Layout.GAP, y = Layout.TOP + Layout.SLOT + Layout.GAP, right = LEFT + wide();
        Theme.slot(g, LEFT, Layout.TOP);
        Theme.text(g, font, Theme.fit(font, thing, right - left), left, Layout.TOP + 5, Theme.TEXT);
        Theme.draw(g, "search_box", LEFT, y, wide(), Layout.BUTTON);
        Theme.textRight(g, font, number, right - Layout.PAD, y + 3, Theme.TEXT);
        return y + Layout.BUTTON + Layout.GAP;
    }
    /** An amount of what a sample shows. */
    private static Component number(net.minecraft.world.item.ItemStack sample, long amount) {
        return Ghost.of(sample).isFluid() ? Text.of("tasks.mb", Text.count(amount)) : Component.literal(Text.count(amount));
    }

    private boolean mayScale() { return longRecipe() && menu.mayCraft() && !menu.draft().made().isEmpty(); }
    private void openScale() {
        setFocused(null);
        // The next notch of the wheel must build on the new amount.
        wheelAt = -1;
        page = Page.SCALE;
    }

    /** Makes the whole recipe larger or smaller. The numbers are those of the server, so they change once it has answered. */
    private void drawScale(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        name(g, Text.of("terminal.scale.title"));
        Draft draft = menu.draft();
        var made = draft.made();
        long amount = Ghost.amount(made);
        int wide = wide(), y = figure(g, Keys.in(minecraft.player.level().registryAccess()).name(made), Text.of("terminal.scale.makes", number(made, amount))), n = Draft.FACTORS.size();
        dev.siliconics.client.ui.FluidPicture.item(g, made, LEFT + 1, Layout.TOP + 1);
        Theme.slotCount(g, font, Entries.slotAmount(Ghost.of(made).isFluid(), amount), LEFT + 1, Layout.TOP + 1, 0xFFFFFFFF);
        for (int i = 0; i < n; i++) {
            int by = Draft.FACTORS.get(i), x = LEFT + Layout.part(i, n, wide), w = Layout.partWidth(i, n, wide);
            pane.button(g, font, Component.literal("x" + by), x, y, w, mouseX, mouseY, draft.canScale(by, false), () -> menu.requestScale(by, false));
            pane.button(g, font, Component.literal("\u00F7" + by), x, y + Layout.BUTTON + Layout.SPLIT, w, mouseX, mouseY, draft.canScale(by, true), () -> menu.requestScale(by, true));
        }
        pane.button(g, font, Text.of("jobs.close"), LEFT + wide - SIDE_BUTTON, foot(), SIDE_BUTTON, mouseX, mouseY, true, this::dismiss);
    }

    /** The title of a box, and the top of the row of buttons that every box ends with. */
    private void name(GuiGraphicsExtractor g, Component title) { Theme.title(g, font, title, 0, 0, boxWide() - 2 * Layout.WORDS); }
    private int foot() { return boxHigh - Layout.MARGIN - Layout.BUTTON; }

    private void add(long delta) {
        // The first button press replaces the starting one, so +64 does not give 65.
        amount = Math.max(1, Math.min(most(), (freshAmount && delta > 1 && amount == 1 ? 0 : amount) + delta));
        freshAmount = false;
    }

    private long most() { return sampleAt < 0 ? 100_000_000 : Ghost.MOST; }

    private void askPlan() {
        // The list may have been sent afresh since the entry was clicked, which changes its number.
        Mirror.Entry current = menu.mirror.entries().stream().filter(e -> e.key().equals(wanted.key())).findFirst().orElse(null);
        if (current == null) {
            page = Page.GRID;
            return;
        }
        int id = current.id();
        long n = amount;
        menu.send(TerminalMenu.ASK, buf -> { buf.writeVarInt(id); buf.writeVarLong(n); });
        page = Page.PLAN;
        pageScroll = 0;
        started = false;
    }

    /** The plan, if there is one to show. */
    private PlanView planned() { return menu.mayCraft() ? menu.planView() : null; }

    private void drawPlan(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        PlanView plan = menu.planView();
        int wide = wide();
        name(g, Text.of("craft.plan", Text.count(amount), Entries.name(wanted.key())));
        int bottom = foot(), box = bottom - Layout.GAP - Layout.STATUS;
        if (!menu.mayCraft()) {
            status(g, LEFT, box, wide, Theme.Level.WARN, Text.of("refused.craft"), Theme.WARN, null);
        } else if (plan == null && menu.planFailed()) {
            status(g, LEFT, box, wide, Theme.Level.BAD, Text.of("craft.failed"), Theme.BAD, null);
        } else if (plan == null) {
            status(g, LEFT, box, wide, Theme.Level.LINK, Text.of("craft.working"), Theme.TEXT, null);
        } else {
            // The last column ends as far from the edge of its row as the words of a box do.
            int last = LEFT + wide - Layout.PAD, second = last - 48, first = second - 48, top = Layout.TOP + Layout.LINE, step = PLAN_ROW + Layout.SPLIT;
            Theme.textRight(g, font, Text.of("craft.available"), first, Layout.TOP, Theme.DIM);
            Theme.textRight(g, font, Text.of("craft.to_craft"), second, Layout.TOP, Theme.DIM);
            Theme.textRight(g, font, Text.of("craft.missing"), last, Layout.TOP, Theme.DIM);
            int fit = (box - Layout.GAP + Layout.SPLIT - top) / step;
            pageScroll = Math.max(0, Math.min(pageScroll, plan.rows().size() - fit));
            for (int i = 0; i < fit && i + pageScroll < plan.rows().size(); i++) {
                PlanView.Row row = plan.rows().get(i + pageScroll);
                int y = top + i * step, name = LEFT + Layout.PAD + 16 + Layout.GAP;
                Theme.row(g, LEFT, y, wide, PLAN_ROW, row.missing() > 0 ? Theme.BAD : Theme.IRON, false);
                Entries.draw(g, font, row.key(), LEFT + Layout.PAD, y + 1);
                Theme.text(g, font, Theme.fit(font, Entries.name(row.key()), first - 36 - name), name, y + 5, row.missing() > 0 ? Theme.BAD : Theme.TEXT);
                number(g, row.key(), row.available(), first, y + 5, Theme.TEXT);
                number(g, row.key(), row.toCraft(), second, y + 5, Theme.TEXT);
                number(g, row.key(), row.missing(), last, y + 5, Theme.BAD);
            }
            Component hardware = Text.of("craft.hardware", Text.size(plan.ramMb() * 1_000), Text.count((long) plan.seconds()));
            if (plan.gaveUp()) status(g, LEFT, box, wide, Theme.Level.BAD, Text.of("craft.too_large"), Theme.BAD, null);
            else if (menu.stockChanged()) status(g, LEFT, box, wide, Theme.Level.WARN, Text.of("craft.stock_changed"), Theme.WARN, null);
            else status(g, LEFT, box, wide, plan.canStart() ? Theme.Level.OK : Theme.Level.WARN, hardware, Theme.TEXT, null);
            if (mouseX >= LEFT && mouseX < LEFT + wide && mouseY >= box && mouseY < box + Layout.STATUS) {
                boxTip(g, List.of(Text.of("craft.ram", Text.size(plan.ramMb() * 1_000), Text.size(plan.freeRamMb() * 1_000)),
                        Text.of("craft.cpu", Text.count((long) plan.operations())), Text.of("craft.batch", Text.count(plan.batch()))));
            }
        }
        pane.button(g, font, Text.of("craft.cancel"), LEFT, bottom, SIDE_BUTTON, mouseX, mouseY, true, this::dismiss);
        pane.button(g, font, Text.of("craft.start"), LEFT + wide - SIDE_BUTTON, bottom, SIDE_BUTTON, mouseX, mouseY, plan != null && plan.canStart() && menu.mayCraft(), () -> {
            menu.send(TerminalMenu.START);
            started = true;
        });
    }

    private void number(GuiGraphicsExtractor g, ResKey key, long n, int right, int y, int colour) {
        if (n > 0) Theme.textRight(g, font, Component.literal(Entries.amount(key, n)), right, y, colour);
    }

    /** Closes the box that is open, whichever it is. */
    private void dismiss() {
        if (page == Page.JOBS) closeJobs();
        else if (page == Page.FILES) closeFiles();
        else {
            if (page == Page.PLAN) menu.send(TerminalMenu.CANCEL_PLAN);
            page = Page.GRID;
        }
    }

    private void openJobs() {
        page = Page.JOBS;
        pageScroll = 0;
        menu.send(TerminalMenu.SHOW_JOBS, buf -> buf.writeBoolean(true));
    }

    private void closeJobs() {
        page = Page.GRID;
        menu.send(TerminalMenu.SHOW_JOBS, buf -> buf.writeBoolean(false));
    }

    private void drawJobs(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        name(g, Text.of("terminal.jobs"));
        int wide = wide();
        int fit = JobTable.fit(foot() - Layout.GAP - Layout.TOP);
        pageScroll = Math.max(0, Math.min(pageScroll, menu.jobRows().size() - fit));
        JobTable.draw(g, font, pane, menu.jobRows(), pageScroll, fit, LEFT, Layout.TOP, wide, mouseX, mouseY,
                id -> menu.send(TerminalMenu.CANCEL_JOB, buf -> buf.writeVarInt(id)));
        pane.button(g, font, Text.of("jobs.close"), LEFT + wide - SIDE_BUTTON, foot(), SIDE_BUTTON, mouseX, mouseY, true, this::closeJobs);
    }

    private void openFiles() {
        page = Page.FILES;
        pageScroll = 0;
        sure = "";
        menu.send(TerminalMenu.SHOW_FILES, buf -> buf.writeBoolean(true));
    }

    private void closeFiles() {
        page = Page.GRID;
        menu.send(TerminalMenu.SHOW_FILES, buf -> buf.writeBoolean(false));
    }

    /** Every recipe file of the network: what it makes, its name and where it is. */
    private void drawFiles(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        List<FileRow> rows = menu.files();
        name(g, Text.of("terminal.files"));
        int wide = wide();
        if (rows.isEmpty()) note(g, LEFT, Layout.TOP, wide, font.split(Text.of("terminal.files.none"), wide - 2 * Layout.PAD).size(), Text.of("terminal.files.none"), Theme.DIM);
        int step = FILE_ROW + Layout.SPLIT, fit = (foot() - Layout.GAP + Layout.SPLIT - Layout.TOP) / step;
        pageScroll = Math.max(0, Math.min(pageScroll, rows.size() - fit));
        for (int i = 0; i < fit && i + pageScroll < rows.size(); i++) {
            int index = i + pageScroll, y = Layout.TOP + i * step, name = LEFT + Layout.PAD + 16 + Layout.GAP;
            FileRow row = rows.get(index);
            String file = row.name();
            ResKey made = RecipeStick.read(row.stack()).result().key();
            boolean open = menu.kind == TerminalKind.PATTERN && menu.mayCraft();
            int right = LEFT + wide - Layout.PAD;
            Theme.row(g, LEFT, y, wide, FILE_ROW, mouseX >= LEFT && mouseX < LEFT + wide && mouseY >= y && mouseY < y + FILE_ROW);
            Entries.draw(g, font, made, LEFT + Layout.PAD, y + 4);
            if (row.drives() && menu.mayCraft()) {
                right -= 44;
                boolean asked = sure.equals(file);
                pane.button(g, font, Text.of(asked ? "terminal.files.sure" : "terminal.files.delete"), right, y + 5, 44, mouseX, mouseY, true, () -> {
                    if (!asked) sure = file;
                    else file(TerminalMenu.DELETE_FILE, index, file);
                });
            }
            if (open && row.stack().has(RecipeStick.LAYOUT.get())) {
                right -= 38;
                pane.button(g, font, Text.of("terminal.files.open"), right, y + 5, 36, mouseX, mouseY, true, () -> {
                    file(TerminalMenu.OPEN_FILE, index, file);
                    closeFiles();
                });
            }
            Theme.text(g, font, Theme.fit(font, Component.literal(file), right - Layout.GAP - name), name, y + 3, Theme.TEXT);
            Theme.text(g, font, Theme.fit(font, row.where(), right - Layout.GAP - name), name, y + 3 + Layout.LINE - 1, row.drives() ? Theme.LINK : Theme.DIM);
            if (mouseX >= LEFT && mouseX < right - 2 && mouseY >= y && mouseY < y + FILE_ROW) {
                boxTip(g, Screen.getTooltipFromItem(minecraft, row.stack()));
            }
        }
        pane.button(g, font, Text.of("jobs.close"), LEFT + wide - SIDE_BUTTON, foot(), SIDE_BUTTON, mouseX, mouseY, true, this::closeFiles);
    }

    private void file(int action, int index, String name) {
        sure = "";
        menu.send(action, buf -> { buf.writeVarInt(index); buf.writeUtf(name, 64); });
    }

    @Override protected int drawerHeight() { return 2 * Layout.MARGIN + 6 * Layout.LINE - 3; }

    @Override protected void drawDrawer(GuiGraphicsExtractor g) {
        TerminalStatus s = status();
        int y = row(g, Layout.MARGIN, "drawer.disk", Text.size(s.usedKb()) + " / " + Text.size(s.capacityKb()), disk());
        y = row(g, y, "drawer.ram", Text.size(s.ramNeedMb() * 1_000) + " / " + Text.size(s.ramMb() * 1_000), mem());
        y = row(g, y, "drawer.speed", Text.percent(s.speed()), net());
        Theme.text(g, font, Text.of("terminal.devices", Text.count(s.devices())), Layout.WORDS, y, Theme.DIM);
        words(g, Layout.WORDS, y + Layout.LINE, DRAWER - Layout.WORDS - Layout.MARGIN, 2, raidText(), Theme.colour(raid()));
    }

    private int row(GuiGraphicsExtractor g, int y, String key, String value, Theme.Level level) {
        Theme.text(g, font, Text.of(key), Layout.WORDS, y, Theme.DIM);
        Theme.textRight(g, font, Component.literal(value), DRAWER - Layout.MARGIN, y, level == Theme.Level.OK ? Theme.TEXT : Theme.colour(level));
        return y + Layout.LINE;
    }

    // ------------------------------------------------------------------ input
    /** What the key that was pressed does with the pointer here, or null if it does nothing now. */
    private @Nullable Runnable action(Predicate<Shortcut> pressed, double x, double y) {
        if (page == Page.JOBS) return pressed.test(Shortcut.JOBS) ? this::closeJobs : null;
        if (page == Page.FILES) return pressed.test(Shortcut.FILES) ? this::closeFiles : null;
        if (page == Page.SCALE) return pressed.test(Shortcut.SCALE) ? this::dismiss : null;
        if (page != Page.GRID) return null;
        Slot sample = sample(x, y);
        if (sample != null) {
            if (pressed.test(Shortcut.AMOUNT)) return () -> openSample(sample);
            // The same as a sneaking right click, which the server reads.
            if (menu.sampleIndex(sample) < Draft.INPUTS && pressed.test(Shortcut.KEEP)) return () -> slotClicked(null, sample.index, 1, ClickType.QUICK_MOVE);
        }
        Entries.Entry e = at(cell(x, y));
        if (e != null && e.craftable() && menu.getCarried().isEmpty() && pressed.test(Shortcut.CRAFT)) return () -> askAmount(e);
        if (pressed.test(Shortcut.SEARCH)) return this::toSearch;
        if (pressed.test(Shortcut.JOBS)) return this::openJobs;
        if (pressed.test(Shortcut.FILES)) return this::openFiles;
        if (menu.kind == TerminalKind.CRAFTING) {
            if (pressed.test(Shortcut.GRID_TO_STORAGE)) return () -> menu.send(TerminalMenu.CLEAR_NETWORK);
            if (pressed.test(Shortcut.GRID_TO_BAG)) return () -> menu.send(TerminalMenu.CLEAR_INVENTORY);
        }
        if (menu.kind == TerminalKind.PATTERN && pressed.test(Shortcut.WRITE)) return () -> menu.send(TerminalMenu.WRITE_STICK);
        if (mayScale() && pressed.test(Shortcut.SCALE)) return this::openScale;
        return null;
    }

    @Override public boolean shortcut(KeyEvent event) {
        // A held key comes again and again, with its letter. This game version does not say which press is a repeat.
        boolean repeat = event.key() == usedKey;
        if (!repeat) eatLetter = false;
        if (getFocused() instanceof EditBox box && box.canConsumeInput() || RecipeViewer.Slot.current != null && RecipeViewer.Slot.current.typing()) return false;
        Runnable action = action(s -> KeyBinds.is(s, event), pointerX, pointerY);
        if (action == null) return false;
        eatLetter = true;
        usedKey = event.key();
        if (!repeat) action.run();
        return true;
    }

    @Override public boolean shortcut(MouseButtonEvent event) {
        usedButton = -1;
        Runnable action = action(s -> KeyBinds.is(s, event), event.x() - leftPos, event.y() - topPos);
        if (action == null) return false;
        usedButton = event.button();
        action.run();
        return true;
    }

    private void toSearch() {
        setFocused(search);
        search.moveCursorToEnd();
        search.setHighlightPos(0);
    }

    private void askAmount(Entries.Entry e) {
        setFocused(null);
        wanted = e.mirrored;
        sampleAt = -1;
        amount = 1;
        freshAmount = true;
        page = Page.AMOUNT;
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        // First, so that our keys come before the game reads a click as the copy of creative mode.
        if (shortcut(event)) return true;
        double x = event.x() - leftPos, y = event.y() - topPos;
        if (page != Page.GRID) {
            if (onBox(event.x(), event.y())) pane.click(boxX(event.x()), boxY(event.y()));
            else dismiss();
            return true;
        }
        int cell = cell(x, y);
        if (cell < 0) {
            if (x >= BAR && x < BAR + BAR_WIDE && y >= TOP && y < TOP + menu.rows() * CELL) {
                drag(y);
                return true;
            }
            if (event.isLeftMouse() && onRecipeBar(x, y)) {
                recipeHeld = true;
                dragRecipe(y);
                return true;
            }
            return super.mouseClicked(event.x(), event.y(), event.button());
        }
        setFocused(null);
        Entries.Entry e = at(cell);
        boolean empty = menu.getCarried().isEmpty();
        if (e != null && e.craftable() && empty && e.count() == 0 && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            askAmount(e);
        } else if ((event.button() == InputConstants.MOUSE_BUTTON_LEFT || event.button() == InputConstants.MOUSE_BUTTON_RIGHT) && (e != null || !empty)) {
            int id = e == null ? -1 : e.mirrored.id();
            boolean right = event.isRightMouse(), shift = event.hasShiftDown();
            menu.send(TerminalMenu.CLICK, buf -> { buf.writeVarInt(id + 1); buf.writeByte(right ? 1 : 0); buf.writeBoolean(shift); });
        }
        return true;
    }

    private void drag(double y) { scroll = barAt(y - TOP, menu.rows() * CELL, maxScroll()); }
    private void dragRecipe(double y) { scrollRecipe(barAt(y - recipeBarTop(), RECIPE_BAR_HIGH, TerminalMenu.RECIPE_SCROLL)); }

    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        double x = event.x() - leftPos;
        if (recipeHeld) {
            if (longRecipe()) dragRecipe(event.y() - topPos);
            return true;
        }
        if (page == Page.GRID && event.isLeftMouse() && x >= BAR && x < BAR + BAR_WIDE) {
            drag(event.y() - topPos);
            return true;
        }
        return page != Page.GRID || super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
    }

    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (event.button() == usedButton) {
            usedButton = -1;
            return true;
        }
        if (recipeHeld) {
            recipeHeld = false;
            return true;
        }
        // A release over the list must not reach the game, which would read it as putting the cursor stack down.
        return page != Page.GRID || cell(event.x() - leftPos, event.y() - topPos) >= 0 || super.mouseReleased(event.x(), event.y(), event.button());
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollY) {
        double scrollX = 0;
        int by = (int) -Math.signum(scrollY);
        if (page == Page.AMOUNT) add(-by);
        else if (page == Page.SCALE) return true;
        else if (page != Page.GRID) pageScroll = Math.max(0, pageScroll + by);
        else if (sample(x - leftPos, y - topPos) != null) wheel(sample(x - leftPos, y - topPos), scrollY != 0 ? scrollY : scrollX);
        else if (onRecipe(x - leftPos, y - topPos)) scrollRecipe(menu.recipeRow() + by);
        else if (cell(x - leftPos, y - topPos) >= 0 || x - leftPos >= BAR) scroll = Math.max(0, Math.min(maxScroll(), scroll + by));
        else return super.mouseScrolled(x, y, scrollY);
        return true;
    }

    private void wheel(Slot slot, double by) {
        if (by == 0) return;
        int at = menu.sampleIndex(slot);
        long now = net.minecraft.Util.getMillis(), from = at == wheelAt && now - wheelTime < 500 ? wheelAmount : Ghost.amount(slot.getItem());
        wheelAt = at;
        wheelTime = now;
        wheelAmount = Ghost.step(from, (int) Math.signum(by), Ghost.of(slot.getItem()).isFluid(), hasShiftDown());
        menu.requestAmount(at, wheelAmount);
    }

    @Override public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        eatLetter = false;
        usedKey = -1;
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers);
        if (shortcut(event)) return true;
        if (page == Page.GRID) return super.keyPressed(event.key(), event.scancode(), event.modifiers());
        if (event.isEscape()) {
            dismiss();
        } else if (page == Page.AMOUNT && event.isConfirmation()) {
            confirm();
        } else if (page == Page.AMOUNT && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE) {
            amount = Math.max(1, amount / 10);
            freshAmount = amount == 1;
        }
        return true;
    }

    @Override public boolean charTyped(char codePoint, int modifiers) {
        CharacterEvent event = new CharacterEvent(codePoint, modifiers);
        if (eatLetter) return true;
        if (page == Page.GRID) return super.charTyped((char) event.codepoint(), event.modifiers());
        int digit = event.codepoint() - '0';
        if (page == Page.AMOUNT && digit >= 0 && digit <= 9) {
            amount = Math.max(1, Math.min(most(), (freshAmount ? 0 : amount * 10) + digit));
            freshAmount = false;
        }
        return true;
    }
}
