package dev.siliconics.client.energy;

import dev.siliconics.Text;
import dev.siliconics.client.ui.SyncedScreen;
import dev.siliconics.client.ui.TextField;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.bank.Windows;
import dev.siliconics.energy.BankMenu;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Fonts;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.menu.Layout;
import java.util.List;
import java.util.Locale;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.entity.player.InventoryPlayer;
import org.jspecify.annotations.Nullable;

/** The whole bank as a window in its casing, what runs in and out of it, and how much of that a player lets through. */
final class BankScreen extends SyncedScreen<BankMenu> {
    private static final int WIDTH = 216, HEIGHT = 143, RIGHT = WIDTH - Layout.WORDS, LEFT = 47;
    /** The casing, and the glass in it. */
    private static final int CASE_X = Layout.MARGIN, CASE_Y = Layout.TOP, CASE_W = 34, CASE_H = 68, WELL_X = CASE_X + 6, WELL_Y = CASE_Y + 6, WELL_W = 22, WELL_H = 56;
    /** Lines beside it: stored, in, out, time and the most it can move. */
    private static final int STORED_Y = 26, IN_Y = 40, OUT_Y = 52, TIME_Y = 66, MOST_Y = 80, LINE_H = 10;
    private static final int RULE_Y = 97, ROW_Y = 104, ROW = 18, FIELD = 88, WHEN_X = LEFT + FIELD + Layout.SPLIT, WHEN = 72, DIGITS = 13;
    /** The green of the level in the world, from its grooves to its bright edge, and the glints on the glass. */
    private static final int GROOVE = 0xFF133D1C, BODY = 0xFF1D622B, LIGHT = 0xFF277D37, SURFACE = 0xFF7CE87B, SHEEN = 0xFF7A8C9E, GLINT = 0xFFB8C8D8;
    private static final int[] ORANGE = {0xFFA84E16, Theme.WARN, Theme.GOLD};

    /** A text box for a limit, and the figure it last showed or sent. */
    private final class Limit {
        final int action, y;
        final LongSupplier now;
        private @Nullable TextField box;
        private long known = -1;

        Limit(int action, int y, LongSupplier now) { this.action = action; this.y = y; this.now = now; }

        void build(Component label) {
            String typed = box == null ? "" : box.getValue();
            box = field(LEFT, y, FIELD, label);
            box.setMaxLength(DIGITS);
            box.setValue(typed);
            box.setResponder(text -> {
                long fe = parsed(text);
                if (fe < 0 || fe == known) return;
                known = fe;
                menu.send(action, buf -> buf.writeVarLong(fe));
            });
        }
        /** Follows the bank, but not while somebody types here. */
        void refresh() {
            if (box == null || box.isFocused() || parsed(box.getValue()) == now.getAsLong()) return;
            known = now.getAsLong();
            box.setValue(Long.toString(known));
        }
        void unit(GuiGraphicsExtractor g) {
            Component unit = Text.of("energy.unit");
            int right = LEFT + FIELD - Layout.GAP;
            if (box != null && LEFT + Layout.GAP + Fonts.width(font, box.getValue()) + Layout.GAP <= right - Fonts.width(font, unit)) Theme.textRight(g, font, unit, right, y + 3, Theme.MUTED);
            if (over(LEFT, y, FIELD, Layout.BUTTON)) tip(g, List.of(Text.of("energy.limit.tip", Text.count(menu.most))));
        }
    }
    private final Limit in = new Limit(BankMenu.LIMIT_IN, ROW_Y, () -> menu.limitIn), out = new Limit(BankMenu.LIMIT_OUT, ROW_Y + ROW, () -> menu.limitOut);

    BankScreen(BankMenu menu, InventoryPlayer inventory, Component title) { super(menu, inventory, title, WIDTH, HEIGHT); }

    private static long parsed(String text) {
        try { return Long.parseLong(text.strip()); } catch (NumberFormatException e) { return -1; }
    }
    /** 540M or 334.8M, never more than there is. */
    private static String brief(long fe) {
        if (fe < 1_000_000) return Text.count(fe);
        double v = fe;
        int unit = -1;
        while (v >= 1_000 && unit < 5) { v /= 1_000; unit++; }
        double tenths = Math.floor(v * 10) / 10;
        return (tenths == Math.rint(tenths) ? Long.toString((long) tenths) : String.format(Locale.UK, "%.1f", tenths)) + "KMBTPE".charAt(unit);
    }
    private Component count() { return Text.of(menu.blocks == 1 ? "energy.block" : "energy.blocks", Text.count(menu.blocks)); }
    @Override protected Component heading() { return Theme.fit(font, title, RIGHT - SPEAKER - Layout.WORDS - Fonts.width(font, count()) - Layout.GAP); }

    @Override protected void build() {
        in.build(Text.of("energy.input"));
        out.build(Text.of("energy.output"));
        when(in, BankMenu.WHEN_IN, "takes", () -> menu.takes);
        when(out, BankMenu.WHEN_OUT, "gives", () -> menu.gives);
    }
    private void when(Limit row, int action, String what, Supplier<String> now) {
        button(WHEN_X, row.y, WHEN, Layout.BUTTON, Component.empty(), () -> menu.send(action)).label(() -> Text.of("energy.when." + now.get()))
                .on(() -> !now.get().equals("always")).tip(() -> List.of(Text.of("energy." + what + "." + now.get())));
    }
    @Override protected void containerTick() {
        super.containerTick();
        in.refresh();
        out.refresh();
    }

    @Override protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        gauge(g);
        line(g, STORED_Y, Text.of("energy.name.stored"), Theme.DIM, Text.of("machine.energy", brief(menu.stored), brief(menu.capacity)), Theme.TEXT);
        line(g, IN_Y, Text.of("energy.name.in"), Theme.DIM, Text.of("energy.rate", (menu.in > 0 ? "+" : "") + Text.count(menu.in)), menu.in > 0 ? Theme.OK : Theme.DIM);
        line(g, OUT_Y, Text.of("energy.name.out"), Theme.DIM, Text.of("energy.rate", (menu.out > 0 ? "-" : "") + Text.count(menu.out)), menu.out > 0 ? Theme.WARN : Theme.DIM);
        time(g);
        line(g, MOST_Y, Text.of("energy.name.most"), Theme.MUTED, Text.of("energy.rate", Text.count(menu.most)), Theme.DIM);
        g.fill(CASE_X, RULE_Y, WIDTH - Layout.MARGIN, RULE_Y + 1, Theme.HEADER);
        g.fill(CASE_X, RULE_Y + 1, WIDTH - Layout.MARGIN, RULE_Y + 2, Theme.EDGE);
        Theme.text(g, font, Text.of("energy.input"), Layout.WORDS, in.y + 3, Theme.DIM);
        Theme.text(g, font, Text.of("energy.output"), Layout.WORDS, out.y + 3, Theme.DIM);
    }
    private void line(GuiGraphicsExtractor g, int y, Component name, int colour, Component value, int bright) {
        Theme.text(g, font, name, LEFT, y, colour);
        Theme.textRight(g, font, value, RIGHT, y, bright);
    }
    private void time(GuiGraphicsExtractor g) {
        long net = menu.in - menu.out;
        if (net == 0) {
            Theme.text(g, font, Text.of(menu.stored >= menu.capacity ? "energy.full" : menu.stored <= 0 ? "energy.empty" : "energy.steady"), LEFT, TIME_Y, Theme.DIM);
            return;
        }
        long seconds = Math.max(0, net > 0 ? menu.capacity - menu.stored : menu.stored) / Math.abs(net) / 20;
        Component left = seconds < 60 ? Text.of("energy.time.seconds", seconds) : seconds < 3_600 ? Text.of("energy.time.minutes", seconds / 60, seconds % 60)
                : Text.of("energy.time.hours", Text.count(seconds / 3_600), seconds / 60 % 60);
        line(g, TIME_Y, Text.of(net > 0 ? "energy.name.full_in" : "energy.name.empty_in"), Theme.DIM, left, Theme.TEXT);
    }

    /** The bank as it stands in the world: steel, an orange line, and a window with the level behind it. */
    private void gauge(GuiGraphicsExtractor g) {
        g.fill(CASE_X, CASE_Y, CASE_X + CASE_W, CASE_Y + CASE_H, Theme.PLATE);
        g.outline(CASE_X, CASE_Y, CASE_W, CASE_H, Theme.EDGE);
        for (int i = 0; i < ORANGE.length; i++) g.fill(WELL_X - 1 + 2 * i, CASE_Y, WELL_X + WELL_W + 1 - 2 * i, CASE_Y + 1, ORANGE[i]);
        // Seams, as between three blocks.
        for (int y = CASE_Y + CASE_H / 3; y < CASE_Y + CASE_H - 1; y += CASE_H / 3 + 1) g.fill(CASE_X + 1, y, CASE_X + CASE_W - 1, y + 1, Theme.PANEL);
        g.fill(WELL_X, WELL_Y, WELL_X + WELL_W, WELL_Y + WELL_H, Theme.SLOT);
        g.outline(WELL_X - 1, WELL_Y - 1, WELL_W + 2, WELL_H + 2, Theme.IRON);
        int foot = WELL_Y + WELL_H, high = level(), top = foot - high;
        for (int y = top; y < foot; y++) {
            int row = y - top, cell = Math.floorMod(foot - 1 - y, 4);
            g.fill(WELL_X, y, WELL_X + WELL_W, y + 1, row == 0 ? SURFACE : row == 1 ? Theme.OK : cell == 0 ? GROOVE : cell == 3 ? LIGHT : BODY);
        }
        g.fill(WELL_X + 2, WELL_Y + 5, WELL_X + 4, WELL_Y + 6, SHEEN);
        g.fill(WELL_X + 3, WELL_Y + 4, WELL_X + 4, WELL_Y + 5, GLINT);
        g.fill(WELL_X + 4, WELL_Y + 3, WELL_X + 5, WELL_Y + 4, SHEEN);
        g.fill(WELL_X + WELL_W - 4, foot - 3, WELL_X + WELL_W - 3, foot - 2, SHEEN);
        g.fill(WELL_X + WELL_W - 3, foot - 4, WELL_X + WELL_W - 2, foot - 3, SHEEN);
    }
    private int level() { return Windows.level(menu.stored, menu.capacity, WELL_H); }

    @Override protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Theme.textRight(g, font, count(), RIGHT - SPEAKER, Layout.WORDS, Theme.DIM);
        in.unit(g);
        out.unit(g);
        // The full figures, which have no room in the line.
        if (over(CASE_X, CASE_Y, CASE_W, CASE_H) || over(LEFT, STORED_Y - 1, RIGHT - LEFT, LINE_H)) tip(g, List.of(Text.of("machine.energy", Text.count(menu.stored), Text.count(menu.capacity))));
    }
}
