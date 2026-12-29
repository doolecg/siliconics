package dev.siliconics.client.terminal;

import dev.siliconics.Text;
import dev.siliconics.automation.RecipeStick;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.terminal.Browse;
import dev.siliconics.core.terminal.Mirror;
import dev.siliconics.mc.CharacterEvent;
import dev.siliconics.mc.Clients;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Fonts;
import dev.siliconics.mc.GuiGraphics;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.InputConstants;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.mc.Menus;
import dev.siliconics.mc.MouseButtonEvent;
import dev.siliconics.mc.Screen;
import dev.siliconics.mc.Stacks;
import dev.siliconics.menu.Layout;
import dev.siliconics.terminal.Draft;
import dev.siliconics.terminal.FileRow;
import dev.siliconics.terminal.Ghost;
import dev.siliconics.terminal.PlanView;
import dev.siliconics.terminal.TerminalKind;
import dev.siliconics.terminal.TerminalMenu;
import dev.siliconics.terminal.TerminalPrefs;
import dev.siliconics.terminal.TerminalStatus;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Slot;
import net.minecraft.util.text.TextFormatting;

/** The terminal: a tall grid of everything stored, the crafting grid below it, and pages for craft requests and jobs. */
final class TerminalScreen extends SyncedScreen<TerminalMenu> {
    private enum Page { GRID, AMOUNT, PLAN, JOBS, FILES }

    private static final int COLUMNS = TerminalMenu.COLUMNS, LEFT = TerminalMenu.LEFT, TOP = TerminalMenu.GRID_TOP, CELL = Layout.SLOT, WIDE = TerminalMenu.WIDTH - 2 * LEFT;
    private static final int BAR = TerminalMenu.BAR, BAR_WIDE = TerminalMenu.BAR_WIDE, THUMB = 16;
    /** The rows of the pages: a plan has one line in each, the files have two. */
    private static final int PLAN_ROW = Layout.SLOT, FILE_ROW = 24, SIDE_BUTTON = 60;
    private static final int[] STEPS = {1, 10, 100, 1_000};
    /** Kept while the game runs, so a search survives closing the screen. */
    private static String query = "";

    private final InventoryPlayer inventory;
    private final Pane pane = new Pane();
    private final Map<ResKey, Entries.Entry> cache = new HashMap<>();
    private List<Entries.Entry> shown = List.of();
    private long seenVersion = -1;
    private String seenSettings = "", seenViewer = "";
    private TextField search, maker, file;
    private int scroll, hovered = -1;

    private Page page = Page.GRID;
    private Mirror.Entry wanted;
    private long amount = 1;
    private boolean freshAmount = true, started;
    private int pageScroll;
    /** The file whose delete button was pressed once. */
    private String sure = "";

    TerminalScreen(TerminalMenu menu, InventoryPlayer inventory, Component title) {
        super(menu, inventory, title, TerminalMenu.WIDTH, menu.height());
        this.inventory = inventory;
    }

    /** Rows that the player's choice gives in a window of the present height. */
    static int rows(TerminalKind kind) {
        int room = (Clients.getWindow(Minecraft.getMinecraft()).getGuiScaledHeight() - Layout.height(Layout.playerY(TOP + Layout.GAP + kind.height)) - 8) / CELL;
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
            button(-22, Layout.TOP + 6 * 24, 24, Layout.TAB, Text.of("terminal.jei"), () -> TerminalPrefs.JEI_SYNC.set(!TerminalPrefs.JEI_SYNC.get()))
                    .tab().on(TerminalPrefs.JEI_SYNC::get).tip(() -> List.of(Text.of(TerminalPrefs.JEI_SYNC.get() ? "terminal.jei.on" : "terminal.jei.off")));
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
    private int endingX() { return TerminalMenu.STICKS_X - Layout.GAP - Fonts.width(font, RecipeStick.ENDING); }

    private dev.siliconics.client.ui.UiButton side(int row, java.util.function.Supplier<String> icon, String key, Runnable press) {
        return button(-22, Layout.TOP + row * 24, 24, Layout.TAB, Text.of(key), press).tab().icon(icon).tip(() -> List.of(Text.of(key)));
    }

    private static void cycle(dev.siliconics.Config.Option<Double> option, int choices) { option.set((double) ((option.get().intValue() + 1) % choices)); }
    private static Browse.Order order() { return Browse.Order.values()[TerminalPrefs.SORT.get().intValue()]; }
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
            menu.relayout(rows(menu.kind));
            Clients.setScreen(minecraft, new TerminalScreen(menu, inventory, title));
            return;
        }
        if (maker != null) {
            maker.visible = menu.draft().processing();
            if (!maker.isFocused() && !maker.getValue().equals(menu.draft().maker())) maker.setValue(menu.draft().maker());
            if (!file.isFocused() && !file.getValue().equals(menu.draft().file())) file.setValue(menu.draft().file());
            file.setHint(Component.literal(menu.suggestedFile()));
        }
        if (syncing()) {
            String theirs = RecipeViewer.Slot.current.search();
            if (!theirs.equals(seenViewer) && !search.isFocused()) {
                seenViewer = theirs;
                search.setValue(theirs);
            }
        }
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
            note(g, LEFT, TOP, COLUMNS * CELL, Fonts.split(font, why, COLUMNS * CELL - 2 * Layout.PAD).size(), why, Theme.WARN);
        }
        int height = menu.rows() * CELL;
        Theme.draw(g, "scrollbar_track", BAR, TOP, BAR_WIDE, height);
        int most = maxScroll();
        Theme.draw(g, most == 0 ? "scrollbar_thumb_disabled" : "scrollbar_thumb", BAR + 2, TOP + 2 + (most == 0 ? 0 : (height - 4 - THUMB) * scroll / most), BAR_WIDE - 4, THUMB);
        if (menu.kind == TerminalKind.PATTERN && !menu.note().isEmpty()) {
            Theme.text(g, font, Theme.fit(font, Text.of("terminal.note." + menu.note(), menu.saved()), TerminalMenu.STICKS_X - Layout.GAP - Layout.WORDS), Layout.WORDS, menu.bottom() + 3 * CELL + Layout.PAD, menu.note().equals("saved") ? Theme.OK : Theme.WARN);
        }
        if (menu.kind == TerminalKind.PATTERN) Theme.text(g, font, Component.literal(RecipeStick.ENDING), endingX(), menu.bottom() + kindFoot() + 3, Theme.TEXT);
    }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (page != Page.GRID) return;
        int cells = menu.rows() * COLUMNS;
        for (int i = 0; i < cells; i++) {
            Entries.Entry e = at(i);
            if (e != null) e.draw(g, font, LEFT + i % COLUMNS * CELL + 1, TOP + i / COLUMNS * CELL + 1);
        }
        // Once for all of them. Each step lifts what follows, and many would lift it over the tooltip and out of view.
        g.nextStratum();
        if (menu.kind == TerminalKind.PATTERN) marks(g);
        for (int i = 0; i < cells; i++) {
            Entries.Entry e = at(i);
            if (e == null) continue;
            int x = LEFT + i % COLUMNS * CELL + 1, y = TOP + i / COLUMNS * CELL + 1;
            if (e.count() > 0) {
                String count = e.key().kind() == ResKey.Kind.ITEM ? Text.brief(e.count()) : Text.brief(e.count() / 1_000) + "B";
                Theme.slotCount(g, font, count, x, y, 0xFFFFFFFF);
                if (e.craftable()) Theme.text(g, font, Component.literal("+"), x, y - 1, Theme.LINK);
            } else {
                Theme.slotCount(g, font, Text.of("terminal.craft_mark").getString(), x, y, Theme.LINK);
            }
        }
    }

    /** The game draws slots higher than a page could be without covering its own tooltip. */
    @Override protected boolean showsSlots() { return page == Page.GRID; }

    /** A fluid sample shows its amount, and an input that comes back after every run has a gold frame. */
    private void marks(GuiGraphicsExtractor g) {
        for (Slot slot : menu.inventorySlots) {
            if (!menu.isSample(slot) || slot.getStack().isEmpty()) continue;
            Ghost ghost = Ghost.of(slot.getStack());
            int x = slot.xPos, y = slot.yPos;
            if (ghost.isFluid()) {
                long mb = ghost.mb();
                Theme.slotCount(g, font, mb >= 1_000 && mb % 1_000 == 0 ? Text.brief(mb / 1_000) + "B" : Text.brief(mb) + "mB", x, y, 0xFFFFFFFF);
            }
            if (ghost.kept()) {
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
        int mouseX = g.mouseX() - guiLeft, mouseY = g.mouseY() - guiTop;
        if (page == Page.GRID) {
            Entries.Entry e = at(cell(mouseX, mouseY));
            int id = e == null ? -1 : e.mirrored.id();
            if (id != hovered) {
                hovered = id;
                menu.send(TerminalMenu.WHERE, buf -> buf.writeVarInt(id + 1));
            }
            if (e != null && Menus.getCarried(menu).isEmpty()) tip(g, tooltip(e));
            return;
        }
        pane.clear();
        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().translate(guiLeft, guiTop);
        Theme.window(g, 0, 0, xSize, ySize, false);
        switch (page) {
            case AMOUNT -> drawAmount(g, mouseX, mouseY);
            case PLAN -> drawPlan(g, mouseX, mouseY);
            case FILES -> drawFiles(g, mouseX, mouseY);
            default -> drawJobs(g, mouseX, mouseY);
        }
        g.pose().popMatrix();
    }

    private List<Component> tooltip(Entries.Entry e) {
        List<Component> lines = new ArrayList<>(e.lines());
        lines.add(Text.of("terminal.stored", Entries.amount(e.key(), e.count())));
        for (TerminalMenu.Place at : menu.places(e.mirrored.id())) lines.add(Text.of("terminal.place", Entries.amount(e.key(), at.count()), at.name()).copy().withStyle(TextFormatting.DARK_GRAY));
        if (e.craftable()) lines.add(Text.of("terminal.can_craft"));
        return lines;
    }

    private void drawAmount(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        name(g, Text.of("craft.amount"));
        Theme.slot(g, LEFT, Layout.TOP);
        Entries.draw(g, font, wanted.key(), LEFT + 1, Layout.TOP + 1);
        int left = LEFT + Layout.SLOT + Layout.GAP, y = Layout.TOP + Layout.SLOT + Layout.GAP, steps = y + Layout.BUTTON + Layout.GAP;
        Theme.text(g, font, Theme.fit(font, Entries.name(wanted.key()), LEFT + WIDE - left), left, Layout.TOP + 5, Theme.TEXT);
        Theme.draw(g, "search_box", LEFT, y, WIDE, Layout.BUTTON);
        Theme.textRight(g, font, Component.literal(Text.count(amount)), LEFT + WIDE - Layout.PAD, y + 3, Theme.TEXT);
        for (int i = 0; i < STEPS.length; i++) {
            int step = STEPS[i];
            pane.button(g, font, Component.literal("+" + Text.count(step)), LEFT + Layout.part(i, STEPS.length, WIDE), steps, Layout.partWidth(i, STEPS.length, WIDE), mouseX, mouseY, true, () -> add(step));
            pane.button(g, font, Component.literal("-" + Text.count(step)), LEFT + Layout.part(i, STEPS.length, WIDE), steps + Layout.BUTTON + Layout.SPLIT, Layout.partWidth(i, STEPS.length, WIDE), mouseX, mouseY, true, () -> add(-step));
        }
        pane.button(g, font, Text.of("craft.cancel"), LEFT, foot(), SIDE_BUTTON, mouseX, mouseY, true, () -> page = Page.GRID);
        pane.button(g, font, Text.of("craft.next"), LEFT + WIDE - SIDE_BUTTON, foot(), SIDE_BUTTON, mouseX, mouseY, true, this::askPlan);
    }

    /** The title of a page, and the top of the row of buttons that every page ends with. */
    private void name(GuiGraphicsExtractor g, Component title) { Theme.title(g, font, title, 0, 0, xSize - 2 * Layout.WORDS); }
    private int foot() { return ySize - Layout.MARGIN - Layout.BUTTON; }

    private void add(long delta) {
        // The first button press replaces the starting one, so +64 does not give 65.
        amount = Math.max(1, Math.min(100_000_000, (freshAmount && delta > 1 ? 0 : amount) + delta));
        freshAmount = false;
    }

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

    private void drawPlan(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        PlanView plan = menu.planView();
        name(g, Text.of("craft.plan", Text.count(amount), Entries.name(wanted.key())));
        int bottom = foot(), box = bottom - Layout.GAP - Layout.STATUS;
        if (!menu.mayCraft()) {
            status(g, LEFT, box, WIDE, Theme.Level.WARN, Text.of("refused.craft"), Theme.WARN, null);
        } else if (plan == null && menu.planFailed()) {
            status(g, LEFT, box, WIDE, Theme.Level.BAD, Text.of("craft.failed"), Theme.BAD, null);
        } else if (plan == null) {
            status(g, LEFT, box, WIDE, Theme.Level.LINK, Text.of("craft.working"), Theme.TEXT, null);
        } else {
            // The last column ends as far from the edge of its row as the words of a box do.
            int last = LEFT + WIDE - Layout.PAD, second = last - 48, first = second - 48, top = Layout.TOP + Layout.LINE, step = PLAN_ROW + Layout.SPLIT;
            Theme.textRight(g, font, Text.of("craft.available"), first, Layout.TOP, Theme.DIM);
            Theme.textRight(g, font, Text.of("craft.to_craft"), second, Layout.TOP, Theme.DIM);
            Theme.textRight(g, font, Text.of("craft.missing"), last, Layout.TOP, Theme.DIM);
            int fit = (box - Layout.GAP + Layout.SPLIT - top) / step;
            pageScroll = Math.max(0, Math.min(pageScroll, plan.rows().size() - fit));
            for (int i = 0; i < fit && i + pageScroll < plan.rows().size(); i++) {
                PlanView.Row row = plan.rows().get(i + pageScroll);
                int y = top + i * step, name = LEFT + Layout.PAD + 16 + Layout.GAP;
                Theme.row(g, LEFT, y, WIDE, PLAN_ROW, row.missing() > 0 ? Theme.BAD : Theme.IRON, false);
                Entries.draw(g, font, row.key(), LEFT + Layout.PAD, y + 1);
                Theme.text(g, font, Theme.fit(font, Entries.name(row.key()), first - 36 - name), name, y + 5, row.missing() > 0 ? Theme.BAD : Theme.TEXT);
                number(g, row.key(), row.available(), first, y + 5, Theme.TEXT);
                number(g, row.key(), row.toCraft(), second, y + 5, Theme.TEXT);
                number(g, row.key(), row.missing(), last, y + 5, Theme.BAD);
            }
            Component hardware = Text.of("craft.hardware", Text.size(plan.ramMb() * 1_000), Text.count((long) plan.seconds()));
            if (plan.gaveUp()) status(g, LEFT, box, WIDE, Theme.Level.BAD, Text.of("craft.too_large"), Theme.BAD, null);
            else if (menu.stockChanged()) status(g, LEFT, box, WIDE, Theme.Level.WARN, Text.of("craft.stock_changed"), Theme.WARN, null);
            else status(g, LEFT, box, WIDE, plan.canStart() ? Theme.Level.OK : Theme.Level.WARN, hardware, Theme.TEXT, null);
            if (mouseX >= LEFT && mouseX < LEFT + WIDE && mouseY >= box && mouseY < box + Layout.STATUS) {
                g.pose().popMatrix();
                tip(g, List.of(Text.of("craft.ram", Text.size(plan.ramMb() * 1_000), Text.size(plan.freeRamMb() * 1_000)),
                        Text.of("craft.cpu", Text.count((long) plan.operations())), Text.of("craft.batch", Text.count(plan.batch()))));
                g.pose().pushMatrix();
                g.pose().translate(guiLeft, guiTop);
            }
        }
        pane.button(g, font, Text.of("craft.cancel"), LEFT, bottom, SIDE_BUTTON, mouseX, mouseY, true, () -> {
            menu.send(TerminalMenu.CANCEL_PLAN);
            page = Page.GRID;
        });
        pane.button(g, font, Text.of("craft.start"), LEFT + WIDE - SIDE_BUTTON, bottom, SIDE_BUTTON, mouseX, mouseY, plan != null && plan.canStart() && menu.mayCraft(), () -> {
            menu.send(TerminalMenu.START);
            started = true;
        });
    }

    private void number(GuiGraphicsExtractor g, ResKey key, long n, int right, int y, int colour) {
        if (n > 0) Theme.textRight(g, font, Component.literal(Entries.amount(key, n)), right, y, colour);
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
        int fit = JobTable.fit(foot() - Layout.GAP - Layout.TOP);
        pageScroll = Math.max(0, Math.min(pageScroll, menu.jobRows().size() - fit));
        JobTable.draw(g, font, pane, menu.jobRows(), pageScroll, fit, LEFT, Layout.TOP, WIDE, mouseX, mouseY,
                id -> menu.send(TerminalMenu.CANCEL_JOB, buf -> buf.writeVarInt(id)));
        pane.button(g, font, Text.of("jobs.close"), LEFT + WIDE - SIDE_BUTTON, foot(), SIDE_BUTTON, mouseX, mouseY, true, this::closeJobs);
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
        if (rows.isEmpty()) note(g, LEFT, Layout.TOP, WIDE, Fonts.split(font, Text.of("terminal.files.none"), WIDE - 2 * Layout.PAD).size(), Text.of("terminal.files.none"), Theme.DIM);
        int step = FILE_ROW + Layout.SPLIT, fit = (foot() - Layout.GAP + Layout.SPLIT - Layout.TOP) / step;
        pageScroll = Math.max(0, Math.min(pageScroll, rows.size() - fit));
        for (int i = 0; i < fit && i + pageScroll < rows.size(); i++) {
            int index = i + pageScroll, y = Layout.TOP + i * step, name = LEFT + Layout.PAD + 16 + Layout.GAP;
            FileRow row = rows.get(index);
            String file = row.name();
            ResKey made = RecipeStick.read(row.stack()).result().key();
            boolean open = menu.kind == TerminalKind.PATTERN && menu.mayCraft();
            int right = LEFT + WIDE - Layout.PAD;
            Theme.row(g, LEFT, y, WIDE, FILE_ROW, mouseX >= LEFT && mouseX < LEFT + WIDE && mouseY >= y && mouseY < y + FILE_ROW);
            Entries.draw(g, font, made, LEFT + Layout.PAD, y + 4);
            if (row.drives() && menu.mayCraft()) {
                right -= 44;
                boolean asked = sure.equals(file);
                pane.button(g, font, Text.of(asked ? "terminal.files.sure" : "terminal.files.delete"), right, y + 5, 44, mouseX, mouseY, true, () -> {
                    if (!asked) sure = file;
                    else file(TerminalMenu.DELETE_FILE, index, file);
                });
            }
            if (open && Stacks.has(row.stack(), RecipeStick.LAYOUT.get())) {
                right -= 38;
                pane.button(g, font, Text.of("terminal.files.open"), right, y + 5, 36, mouseX, mouseY, true, () -> {
                    file(TerminalMenu.OPEN_FILE, index, file);
                    closeFiles();
                });
            }
            Theme.text(g, font, Theme.fit(font, Component.literal(file), right - Layout.GAP - name), name, y + 3, Theme.TEXT);
            Theme.text(g, font, Theme.fit(font, row.where(), right - Layout.GAP - name), name, y + 3 + Layout.LINE - 1, row.drives() ? Theme.LINK : Theme.DIM);
            if (mouseX >= LEFT && mouseX < right - 2 && mouseY >= y && mouseY < y + FILE_ROW) {
                g.pose().popMatrix();
                tip(g, Screen.getTooltipFromItem(minecraft, row.stack()));
                g.pose().pushMatrix();
                g.pose().translate(guiLeft, guiTop);
            }
        }
        pane.button(g, font, Text.of("jobs.close"), LEFT + WIDE - SIDE_BUTTON, foot(), SIDE_BUTTON, mouseX, mouseY, true, this::closeFiles);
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
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        double x = event.x() - guiLeft, y = event.y() - guiTop;
        if (page != Page.GRID) {
            pane.click(x, y);
            return true;
        }
        int cell = cell(x, y);
        if (cell < 0) {
            if (x >= BAR && x < BAR + BAR_WIDE && y >= TOP && y < TOP + menu.rows() * CELL) {
                drag(y);
                return true;
            }
            return super.mouseClicked(event.x(), event.y(), event.button());
        }
        setFocused(null);
        Entries.Entry e = at(cell);
        boolean empty = Menus.getCarried(menu).isEmpty();
        boolean middle = event.button() == 2;
        if (e != null && e.craftable() && empty && (middle || e.count() == 0 && event.isLeftMouse())) {
            wanted = e.mirrored;
            amount = 1;
            freshAmount = true;
            page = Page.AMOUNT;
        } else if ((event.isLeftMouse() || event.isRightMouse()) && (e != null || !empty)) {
            int id = e == null ? -1 : e.mirrored.id();
            boolean right = event.isRightMouse(), shift = event.hasShiftDown();
            menu.send(TerminalMenu.CLICK, buf -> { buf.writeVarInt(id + 1); buf.writeByte(right ? 1 : 0); buf.writeBoolean(shift); });
        }
        return true;
    }

    private void drag(double y) { scroll = (int) Math.round(Math.max(0, Math.min(1, (y - TOP - 2 - THUMB / 2) / (menu.rows() * CELL - 4 - THUMB))) * maxScroll()); }

    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        double x = event.x() - guiLeft;
        if (page == Page.GRID && event.isLeftMouse() && x >= BAR && x < BAR + BAR_WIDE) {
            drag(event.y() - guiTop);
            return true;
        }
        return page != Page.GRID || super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
    }

    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        // A release over the list must not reach the game, which would read it as putting the cursor stack down.
        return page != Page.GRID || cell(event.x() - guiLeft, event.y() - guiTop) >= 0 || super.mouseReleased(event.x(), event.y(), event.button());
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int by = (int) -Math.signum(scrollY);
        if (page == Page.AMOUNT) add(-by);
        else if (page != Page.GRID) pageScroll = Math.max(0, pageScroll + by);
        else if (cell(x - guiLeft, y - guiTop) >= 0 || x - guiLeft >= BAR) scroll = Math.max(0, Math.min(maxScroll(), scroll + by));
        else return super.mouseScrolled(x, y, scrollX, scrollY);
        return true;
    }

    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers);
        if (page == Page.GRID) return super.keyPressed(event.key(), event.scancode(), event.modifiers());
        if (event.isEscape()) {
            if (page == Page.JOBS) closeJobs();
            else if (page == Page.FILES) closeFiles();
            else {
                if (page == Page.PLAN) menu.send(TerminalMenu.CANCEL_PLAN);
                page = Page.GRID;
            }
        } else if (page == Page.AMOUNT && event.isConfirmation()) {
            askPlan();
        } else if (page == Page.AMOUNT && event.key() == InputConstants.KEY_BACKSPACE) {
            amount = Math.max(1, amount / 10);
            freshAmount = amount == 1;
        }
        return true;
    }

    @Override public boolean charTyped(char codePoint, int modifiers) {
        CharacterEvent event = new CharacterEvent(codePoint, modifiers);
        if (page == Page.GRID) return super.charTyped((char) event.codepoint(), event.modifiers());
        int digit = event.codepoint() - '0';
        if (page == Page.AMOUNT && digit >= 0 && digit <= 9) {
            amount = Math.max(1, Math.min(100_000_000, (freshAmount ? 0 : amount * 10) + digit));
            freshAmount = false;
        }
        return true;
    }
}
