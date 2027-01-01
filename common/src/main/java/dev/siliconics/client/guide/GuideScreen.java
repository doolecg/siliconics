package dev.siliconics.client.guide;

import dev.siliconics.core.Maths;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.client.ui.UiButton;
import dev.siliconics.core.guide.Flow;
import dev.siliconics.core.guide.GuideBlock;
import dev.siliconics.core.guide.GuidePage;
import dev.siliconics.core.guide.GuideSearch;
import dev.siliconics.core.guide.Span;
import dev.siliconics.guide.GuideIndex;
import dev.siliconics.guide.GuideRecipes;
import dev.siliconics.guide.GuideScene;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.GuiPipeline;
import dev.siliconics.mc.MouseButtonEvent;
import dev.siliconics.menu.Layout;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The guidebook: its contents and a search box on the left, one page on the right. */
final class GuideScreen extends Screen {
    private static final int LINE = 12, ICON_LINE = 18, SLOT = 18, BAR = 4, GAP = 8, BACK = 42;
    /** From the edge of the screen to the book, and the widest line that is still easy to follow. */
    private static final int EDGE = 8, WIDEST = 560;

    /** Where the reader was when the book was last closed. */
    private static String last = "getting_started";

    /** A line of the list on the left: a category, or a page. */
    private record Entry(Component label, @Nullable String page) {}
    /** Laid-out table measurements and wrapped cells for one page width. */
    private record TableLayout(int[] widths, int[] rowHeights, List<List<List<List<Flow.Piece>>>> cells) {}

    private final GuideIndex book;
    private final Deque<String> history = new ArrayDeque<>();
    private final Map<String, ScenePlayer> scenes = new HashMap<>();
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, ItemStack> stackCache = new HashMap<>();
    private final Map<Object, List<List<Flow.Piece>>> flowCache = new IdentityHashMap<>();
    private final Map<GuideBlock.Table, TableLayout> tableCache = new IdentityHashMap<>();
    private @Nullable String laidPage;
    private int laidWidth = -1;
    private String page;
    private List<Entry> entries = List.of();
    private String query = "";
    private int scroll, contentHeight, listScroll;
    private int left, top, wide, tall, listWide;
    private float partial;
    private int age;
    private UiButton back;
    private @Nullable ScenePlayer turning;

    GuideScreen(GuideIndex book, @Nullable String open) {
        super(Component.translatable("siliconics.guide.title"));
        this.book = book;
        this.page = book.pages().containsKey(last) ? last : book.pages().keySet().iterator().next();
        if (open != null) go(open);
    }

    @Override protected void init() {
        wide = width - 2 * EDGE;
        tall = height - 2 * EDGE;
        left = top = EDGE;
        listWide = Math.min(160, wide / 3);
        TextField search = new TextField(left + Layout.MARGIN, top + Layout.TOP, listWide - Layout.MARGIN, Component.translatable("siliconics.guide.search"));
        search.setHint(Component.translatable("siliconics.guide.search"));
        search.setValue(query);
        search.setResponder(this::search);
        addRenderableWidget(search);
        back = addRenderableWidget(new UiButton(left + wide - Layout.MARGIN - BACK, top + 5, BACK, Layout.BUTTON, Component.translatable("siliconics.guide.back"), this::back));
        list();
    }

    private void search(String text) {
        query = text;
        listScroll = 0;
        list();
    }

    private void list() {
        List<Entry> out = new ArrayList<>();
        if (query.isBlank()) {
            String category = "";
            for (var e : book.pages().entrySet()) {
                if (!e.getValue().category().equals(category)) {
                    category = e.getValue().category();
                    out.add(new Entry(Component.translatable("siliconics.guide.category." + category), null));
                }
                out.add(new Entry(Component.literal(e.getValue().title()), e.getKey()));
            }
        } else {
            for (String id : GuideSearch.find(book.pages(), query, GuideScreen::name)) out.add(new Entry(Component.literal(book.pages().get(id).title()), id));
            if (out.isEmpty()) out.add(new Entry(Component.translatable("siliconics.guide.nothing"), null));
        }
        entries = out;
    }

    private static String name(String item) {
        ItemStack stack = Draw.stack(item);
        return stack.isEmpty() ? item : stack.getHoverName().getString();
    }

    /** Shows a page and remembers the one before it. */
    void go(String id) {
        if (!book.pages().containsKey(id) || id.equals(page)) return;
        history.push(page);
        show(id);
    }

    private void back() {
        if (!history.isEmpty()) show(history.pop());
    }

    private void show(String id) {
        page = last = id;
        scroll = 0;
        scenes.clear();
        turning = null;
    }

    @Override public void tick() {
        age++;
        scenes.values().forEach(ScenePlayer::tick);
    }

    @Override public boolean isPauseScreen() { return false; }

    // ------------------------------------------------------------------ drawing
    @Override public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        background(gui, mouseX, mouseY, partialTick);
        super.render(gui, mouseX, mouseY, partialTick);
    }

    /** On this version a screen draws its own background, before its widgets. */
    private void background(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        renderBackground(gui);
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, mouseX, mouseY);
        partial = minecraft.getFrameTime();
        hits.clear();
        back.active = !history.isEmpty();
        Theme.window(g, left, top, wide, tall, false);
        Theme.title(g, font, title, left, top, listWide - Layout.WORDS);
        Theme.title(g, font, Component.literal(book.pages().get(page).title()), pageLeft() - Layout.WORDS + 1, top, wide - listWide - 2 * Layout.GAP - Layout.MARGIN - BACK);
        drawList(g);
        drawPage(g);
        for (Hit hit : hits) {
            if (hit.tip() != null && hit.contains(g.mouseX(), g.mouseY())) {
                if (hit.tip().isEmpty()) continue;
                g.setTooltipForNextFrame(font, hit.tip(), g.mouseX(), g.mouseY());
            }
        }
    }

    private int listTop() { return top + Layout.TOP + Layout.BUTTON + Layout.GAP; }
    private int listBottom() { return top + tall - Layout.MARGIN; }
    private int pageLeft() { return left + listWide + Layout.GAP; }
    private int pageTop() { return top + Layout.TOP; }
    private int pageRight() { return left + wide - Layout.MARGIN; }
    private int pageBottom() { return top + tall - Layout.MARGIN; }

    private void drawList(GuiGraphicsExtractor g) {
        int x = left + Layout.MARGIN + 1, w = listWide - Layout.MARGIN - 2, rows = (listBottom() - listTop() - 4) / Layout.LINE;
        Theme.draw(g, "inset", x - 1, listTop(), w + 2, listBottom() - listTop());
        listScroll = Maths.clamp(listScroll, 0, Math.max(0, entries.size() - rows));
        for (int i = 0; i < rows && i + listScroll < entries.size(); i++) {
            Entry entry = entries.get(i + listScroll);
            int y = listTop() + 2 + i * Layout.LINE;
            if (entry.page() == null) {
                Theme.text(g, font, Theme.fit(font, entry.label(), w - BAR - Layout.PAD), x + Layout.PAD - 1, y + 2, Theme.WARN);
                continue;
            }
            boolean chosen = entry.page().equals(page), over = Hit.over(g, x, y, w - BAR, Layout.LINE);
            if (chosen || over) g.fill(x, y, x + w - BAR, y + Layout.LINE, chosen ? Theme.PLATE : Theme.HEADER);
            Theme.text(g, font, Theme.fit(font, entry.label(), w - BAR - 2 * Layout.PAD), x + 2 * Layout.PAD - 1, y + 2, chosen ? Theme.TEXT : Theme.DIM);
            String id = entry.page();
            hits.add(new Hit(x, y, w - BAR, Layout.LINE, () -> go(id), null));
        }
        scrollbar(g, x + w - BAR, listTop() + 2, rows * Layout.LINE, listScroll, rows, entries.size());
    }

    private static void scrollbar(GuiGraphicsExtractor g, int x, int y, int h, int at, int seen, int all) {
        if (all <= seen) return;
        g.fill(x + 1, y, x + BAR - 1, y + h, Theme.HEADER);
        int thumb = Math.max(8, h * seen / all);
        int down = (h - thumb) * at / (all - seen);
        g.fill(x + 1, y + down, x + BAR - 1, y + down + thumb, Theme.IRON);
    }

    private ItemStack stack(String id) { return stackCache.computeIfAbsent(id, Draw::stack); }

    private void drawPage(GuiGraphicsExtractor g) {
        int x0 = pageLeft(), y0 = pageTop(), x1 = pageRight(), y1 = pageBottom();
        Theme.draw(g, "inset", x0, y0, x1 - x0, y1 - y0);
        int room = x1 - x0 - 2 * Layout.PAD - 2 - BAR, width = Math.min(room, WIDEST), x = x0 + Layout.PAD + (room - width) / 2, seen = y1 - y0 - 4;
        if (!page.equals(laidPage) || width != laidWidth) {
            laidPage = page;
            laidWidth = width;
            flowCache.clear();
            tableCache.clear();
        }
        scroll = Maths.clamp(scroll, 0, Math.max(0, contentHeight - seen));
        g.enableScissor(x0 + 1, y0 + 2, x1 - 1, y1 - 2);
        int before = hits.size();
        int start = y0 + 6 - scroll, y = start;
        GuidePage shown = book.pages().get(page);
        for (GuideBlock block : shown.blocks()) y = draw(g, block, x, y, width) + GAP;
        g.disableScissor();
        contentHeight = y - start + 4;
        // What has scrolled out of the window cannot be clicked.
        for (int i = hits.size() - 1; i >= before; i--) {
            Hit hit = hits.get(i);
            if (hit.y() + hit.h() <= y0 || hit.y() >= y1) hits.remove(i);
        }
        scrollbar(g, x1 - BAR - 1, y0 + 2, seen, scroll, seen, contentHeight);
    }

    private int draw(GuiGraphicsExtractor g, GuideBlock block, int x, int y, int width) {
        if (block instanceof GuideBlock.Heading h) return heading(g, h, x, y, width);
        if (block instanceof GuideBlock.Paragraph p) return text(g, p.spans(), x, y, width, Theme.TEXT);
        if (block instanceof GuideBlock.Bullets b) return bullets(g, b, x, y, width);
        if (block instanceof GuideBlock.Table t) return table(g, t, x, y, width);
        if (block instanceof GuideBlock.Code c) return code(g, c, x, y, width);
        if (block instanceof GuideBlock.Picture p) return picture(g, p, x, y, width);
        if (block instanceof GuideBlock.Recipe r) return recipe(g, r, x, y, width);
        return scene(g, (GuideBlock.Scene) block, x, y, width);
    }

    private int heading(GuiGraphicsExtractor g, GuideBlock.Heading heading, int x, int y, int width) {
        List<List<Flow.Piece>> lines = flowCache.computeIfAbsent(heading,
                h -> Flow.lay(heading.spans().stream().map(s -> new Span(s.kind(), s.text(), s.target(), true)).toList(), width, 16, this::measure));
        int end = drawLines(g, lines, x, y + GAP, Theme.WARN);
        g.fill(x, end, x + width, end + 1, Theme.EDGE);
        return end + 1;
    }

    private Component styled(String words, boolean bold) { return Component.literal(words).withStyle(s -> s.withBold(bold)); }
    private int measure(String words, boolean bold) { return font.width(styled(words, bold)); }

    private int text(GuiGraphicsExtractor g, List<Span> spans, int x, int y, int width, int colour) {
        return drawLines(g, lay(spans, width), x, y, colour);
    }
    private List<List<Flow.Piece>> lay(List<Span> spans, int width) { return flowCache.computeIfAbsent(spans, s -> Flow.lay(spans, width, 16, this::measure)); }

    private int drawLines(GuiGraphicsExtractor g, List<List<Flow.Piece>> lines, int x, int y, int colour) {
        for (List<Flow.Piece> line : lines) {
            boolean pictures = line.stream().anyMatch(p -> p.span().kind() == Span.Kind.ICON);
            int height = pictures ? ICON_LINE : LINE, at = y + (height - LINE) / 2 + 1;
            for (Flow.Piece piece : line) {
                Span span = piece.span();
                int px = x + piece.x();
                switch (span.kind()) {
                    case TEXT -> g.text(font, styled(piece.text(), span.bold()), px, at, colour, true);
                    case ICON -> item(g, span.target(), px, y);
                    case PAGE, ITEM -> {
                        String to = span.kind() == Span.Kind.PAGE ? span.target() : book.page(span.target());
                        ItemStack tip = span.kind() == Span.Kind.ITEM ? stack(span.target()) : null;
                        boolean over = Hit.over(g, px, at - 1, piece.width(), LINE);
                        g.text(font, styled(piece.text(), span.bold()), px, at, Theme.LINK, true);
                        if (over) g.fill(px, at + 8, px + piece.width(), at + 9, Theme.LINK);
                        hits.add(new Hit(px, at - 1, piece.width(), LINE, to == null ? null : () -> go(to), tip));
                    }
                }
            }
            y += height;
        }
        return y;
    }

    /** An item that shows its tooltip and leads to its page. */
    private void item(GuiGraphicsExtractor g, String id, int x, int y) {
        ItemStack stack = stack(id);
        Draw.item(g, stack, x, y);
        String to = book.page(id);
        hits.add(new Hit(x, y, 16, 16, to == null ? null : () -> go(to), stack));
        if (stack.isEmpty() && Hit.over(g, x, y, 16, 16)) {
            g.setTooltipForNextFrame(font, Component.translatable("siliconics.guide.missing", id), g.mouseX(), g.mouseY());
        }
    }

    private int bullets(GuiGraphicsExtractor g, GuideBlock.Bullets list, int x, int y, int width) {
        int in = list.numbered() && list.entries().size() > 9 ? 18 : 12;
        for (int i = 0; i < list.entries().size(); i++) {
            List<Span> entry = list.entries().get(i);
            // Level with the first line, which is higher with a picture in it.
            int at = y + (lay(entry, width - in).stream().limit(1).flatMap(List::stream).anyMatch(p -> p.span().kind() == Span.Kind.ICON) ? (ICON_LINE - LINE) / 2 : 0);
            if (list.numbered()) {
                Theme.text(g, font, Component.literal((i + 1) + "."), x, at + 1, Theme.DIM);
            } else {
                g.fill(x + 2, at + 4, x + 4, at + 6, Theme.DIM);
            }
            y = text(g, entry, x + in, y, width - in, Theme.TEXT) + 3;
        }
        return y;
    }

    private int table(GuiGraphicsExtractor g, GuideBlock.Table table, int x, int y, int width) {
        TableLayout layout = tableCache.computeIfAbsent(table, t -> layoutTable(t, width));
        for (int r = 0; r < layout.cells().size(); r++) {
            int cx = x, bottom = y + layout.rowHeights()[r] + 1;
            if (r % 2 == 0 && r > 0) g.fill(x - 2, y - 1, x + width, bottom, Theme.HEADER);
            List<List<List<Flow.Piece>>> row = layout.cells().get(r);
            for (int c = 0; c < row.size(); c++) {
                drawLines(g, row.get(c), cx, y, r == 0 ? Theme.DIM : Theme.TEXT);
                cx += layout.widths()[c] + 8;
            }
            y = bottom + 1;
            if (r == 0) g.fill(x, y - 1, x + width, y, Theme.EDGE);
        }
        return y;
    }

    private TableLayout layoutTable(GuideBlock.Table table, int width) {
        int columns = table.rows().get(0).size();
        int[] natural = new int[columns];
        for (List<List<Span>> row : table.rows()) {
            for (int c = 0; c < columns; c++) {
                int w = 0;
                for (Span s : row.get(c)) w += s.kind() == Span.Kind.ICON ? 16 : measure(s.text(), s.bold());
                natural[c] = Math.max(natural[c], w);
            }
        }
        int[] widths = Flow.columns(natural, width, 8);
        int[] rowHeights = new int[table.rows().size()];
        List<List<List<List<Flow.Piece>>>> cells = new ArrayList<>(table.rows().size());
        for (int r = 0; r < table.rows().size(); r++) {
            int height = LINE;
            List<List<List<Flow.Piece>>> laidRow = new ArrayList<>(columns);
            for (int c = 0; c < columns; c++) {
                List<List<Flow.Piece>> lines = Flow.lay(table.rows().get(r).get(c), widths[c], 16, this::measure);
                laidRow.add(lines);
                height = Math.max(height, linesHeight(lines));
            }
            rowHeights[r] = height;
            cells.add(laidRow);
        }
        return new TableLayout(widths, rowHeights, cells);
    }

    private static int linesHeight(List<List<Flow.Piece>> lines) {
        int height = 0;
        for (List<Flow.Piece> line : lines) {
            height += line.stream().anyMatch(p -> p.span().kind() == Span.Kind.ICON) ? ICON_LINE : LINE;
        }
        return height;
    }

    private int code(GuiGraphicsExtractor g, GuideBlock.Code code, int x, int y, int width) {
        int bottom = y + code.lines().size() * 10 + 6;
        g.fill(x, y, x + width, bottom, Theme.HEADER);
        int at = y + 4;
        for (String line : code.lines()) {
            Theme.text(g, font, Component.literal(line), x + 5, at, line.stripLeading().startsWith("#") ? Theme.DIM : Theme.TEXT);
            at += 10;
        }
        return bottom;
    }

    private int picture(GuiGraphicsExtractor g, GuideBlock.Picture picture, int x, int y, int width) {
        int w = Math.min(width, picture.width()), h = picture.height() * w / picture.width();
        g.blit(GuiPipeline.TEXTURED, new ResourceLocation(picture.texture()), x + (width - w) / 2, y, 0, 0, w, h, w, h);
        return y + h;
    }

    private int recipe(GuiGraphicsExtractor g, GuideBlock.Recipe recipe, int x, int y, int width) {
        List<GuideRecipes.Card> cards = GuideClient.cards(recipe.byId(), recipe.id());
        if (cards == null) return note(g, Component.translatable("siliconics.guide.loading"), x, y, width);
        if (cards.isEmpty()) {
            boolean unknown = !recipe.byId() && stack(recipe.id()).isEmpty();
            return note(g, unknown ? Component.translatable("siliconics.guide.missing", recipe.id()) : Component.translatable("siliconics.guide.no_recipe"), x, y, width);
        }
        for (GuideRecipes.Card card : cards) y = card(g, card, x, y, width) + 2;
        return y - 2;
    }

    private int note(GuiGraphicsExtractor g, Component words, int x, int y, int width) {
        for (var line : font.split(words, width)) {
            g.text(font, line, x, y, Theme.DIM, true);
            y += LINE;
        }
        return y;
    }

    private int card(GuiGraphicsExtractor g, GuideRecipes.Card card, int x, int y, int width) {
        int columns = Math.max(1, card.width()), rows = Math.max(1, (card.inputs().size() + columns - 1) / columns);
        int w = columns * SLOT + 40 + SLOT, h = Math.max(rows * SLOT, SLOT * 2);
        // A single row stands level with the output, which is in the middle.
        int start = x + Math.max(0, (width - w) / 2), top = y + (h - rows * SLOT) / 2;
        for (int i = 0; i < card.inputs().size(); i++) {
            List<ItemStack> options = card.inputs().get(i);
            // Where several items will do, they take turns.
            slot(g, options.isEmpty() ? ItemStack.EMPTY : options.get(age / 20 % options.size()), start + i % columns * SLOT, top + i / columns * SLOT);
        }
        int middle = y + (h - SLOT) / 2, to = start + columns * SLOT + 40;
        Draw.line(g, start + columns * SLOT + 8, middle + 9, to - 8, middle + 9, Theme.DIM);
        if (!card.station().isEmpty()) slotless(g, card.station(), start + columns * SLOT + 12, middle - 8);
        slot(g, card.output(), to, middle);
        y += h;
        for (Component line : card.notes()) y = note(g, line, start, y + 1, width);
        return y;
    }

    private void slot(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        Theme.slot(g, x, y);
        if (stack.isEmpty()) return;
        slotless(g, stack, x + 1, y + 1);
        if (stack.getCount() > 1) g.itemDecorations(font, stack, x + 1, y + 1);
    }

    private void slotless(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        g.item(stack, x, y);
        String to = book.page(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        hits.add(new Hit(x, y, 16, 16, to == null ? null : () -> go(to), stack));
    }

    private int scene(GuiGraphicsExtractor g, GuideBlock.Scene block, int x, int y, int width) {
        GuideScene scene = book.scenes().get(block.id());
        if (scene == null) return note(g, Component.translatable("siliconics.guide.missing", block.id()), x, y, width);
        ScenePlayer player = scenes.computeIfAbsent(block.id(), id -> new ScenePlayer(scene));
        return y + player.draw(g, font, x, y, width, Maths.clamp((pageBottom() - pageTop()) * 3 / 5, 90, 240), partial, hits, pageTop(), pageBottom(), () -> minecraft.setScreen(new SceneScreen(book, List.of(block.id()), ItemStack.EMPTY, this)));
    }

    // ------------------------------------------------------------------ input
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (super.mouseClicked(event.x(), event.y(), event.button())) return true;
        for (Hit hit : hits) {
            if (hit.press() != null && hit.contains(event.x(), event.y())) {
                hit.press().run();
                return true;
            }
        }
        turning = scenes.values().stream().filter(s -> s.overView(event.x(), event.y())).findFirst().orElse(null);
        return turning != null;
    }

    @Override public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (turning == null) return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
        turning.drag(dx, dy);
        return true;
    }

    @Override public boolean mouseReleased(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        turning = null;
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    @Override public boolean mouseScrolled(double x, double y, double scrollY) {
        double scrollX = 0;
        if (x < pageLeft()) listScroll -= (int) Math.signum(scrollY) * 3;
        else scroll -= (int) (scrollY * 20);
        return true;
    }
}
