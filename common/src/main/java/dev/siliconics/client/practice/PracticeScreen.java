package dev.siliconics.client.practice;

import dev.siliconics.client.ui.Theme;
import dev.siliconics.client.ui.UiButton;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.menu.Layout;
import dev.siliconics.practice.Course;
import dev.siliconics.practice.Practice;
import dev.siliconics.practice.Stations;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** All of the guide world in one list: the chapters on the left, and both sides of the street of examples beside them. */
final class PracticeScreen extends Screen {
    private static final int ROW = Layout.BUTTON + Layout.SPLIT, LED = 6 + Layout.SPLIT, APART = Layout.WORDS;
    /** The widths of the three columns, and where each begins, counted from the first. */
    private static final int[] COLUMNS = {150, 112, 112}, AT = {0, COLUMNS[0] + APART, COLUMNS[0] + COLUMNS[1] + 2 * APART};
    private static final int WIDE = AT[2] + COLUMNS[2] + 2 * Layout.PAD, WIDTH = WIDE + 2 * Layout.MARGIN, ITEMS = 112, SKIP = 84;
    /** The stops on the left of the street, which come first in the list. */
    private static final int BUILD = Stations.STOPS.indexOf("jobs"), ROWS = Math.max(Course.ORDER.size(), Math.max(BUILD, Stations.STOPS.size() - BUILD));
    private static final int BOX = Layout.LINE + ROWS * ROW - Layout.SPLIT + 2 * Layout.PAD, TALL = Layout.TOP + BOX + Layout.MARGIN;
    private int left, top;

    PracticeScreen() { super(PracticeClient.text("guide")); }

    private static boolean street() { return (Object) PracticeClient.state() instanceof PracticeClient.State s && s.chapter() == Course.STREET; }
    /** Whether the examples are being built, and nothing else can be chosen. */
    private static boolean busy() { return street() && PracticeClient.state().phase() == Practice.Phase.BUILDING; }
    private static boolean current(int chapter) { return (Object) PracticeClient.state() instanceof PracticeClient.State s && s.chapter() == chapter; }

    private int column(int i) { return left + Layout.MARGIN + Layout.PAD + AT[i]; }
    private int row(int i) { return top + Layout.TOP + Layout.PAD + Layout.LINE + i * ROW; }

    @Override protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - TALL) / 2;
        for (int i = 0; i < Course.ORDER.size(); i++) {
            int which = Course.ORDER.get(i);
            addRenderableWidget(new UiButton(column(0) + LED, row(i), COLUMNS[0] - LED, Layout.BUTTON, PracticeClient.title(which), () -> ask(Practice.START, which))
                    .on(() -> current(which)).usable(() -> !busy()).tip(() -> List.of(PracticeClient.text(current(which) ? "restart" : "start"), PracticeClient.text("start.tip"))));
        }
        for (int i = 0; i < Stations.STOPS.size(); i++) {
            int which = i, side = i < BUILD ? 0 : 1;
            addRenderableWidget(new UiButton(column(1 + side), row(i - side * BUILD), COLUMNS[1 + side], Layout.BUTTON, stop(i, ""), () -> ask(Practice.VISIT, which)).usable(() -> !busy()).tip(() -> visit(which)));
        }
        // Help for the step in hand, or a way to have the street again as it was.
        int right = left + WIDTH - Layout.MARGIN, y = top + (Layout.TOP - Layout.BUTTON) / 2;
        addRenderableWidget(new UiButton(right - SKIP, y, SKIP, Layout.BUTTON, PracticeClient.text("skip"), () -> ask(Practice.SKIP, 0)).shown(() -> !street()));
        addRenderableWidget(new UiButton(right - SKIP - Layout.GAP - ITEMS, y, ITEMS, Layout.BUTTON, PracticeClient.text("items"), () -> ask(Practice.ITEMS, 0)).shown(() -> !street())
                .tip(() -> List.of(PracticeClient.text("items.tip"))));
        addRenderableWidget(new UiButton(right - ITEMS, y, ITEMS, Layout.BUTTON, PracticeClient.text("again"), () -> ask(Practice.START, Course.STREET)).shown(PracticeScreen::street).usable(() -> !busy())
                .tip(() -> List.of(PracticeClient.text("again.tip"))));
        refresh();
    }
    private void refresh() { for (var w : children()) if (w instanceof UiButton b) b.refresh(); }
    @Override public void tick() { refresh(); }

    private static Component stop(int stop, String part) { return Component.translatable("siliconics.tour.bay." + Stations.STOPS.get(stop) + part); }
    private static List<Component> visit(int stop) {
        List<Component> out = new ArrayList<>(List.of(stop(stop, ".sub")));
        if (!street()) out.add(PracticeClient.text("visit.tip"));
        return out;
    }

    private void ask(int what, int which) {
        PracticeClient.ask(what, which);
        onClose();
    }

    @Override public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        background(gui, mouseX, mouseY, partialTick);
        super.render(gui, mouseX, mouseY, partialTick);
    }

    /** On this version a screen draws its own background, before its widgets. */
    private void background(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        renderBackground(gui);
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, mouseX, mouseY);
        Theme.window(g, left, top, WIDTH, TALL, false);
        Theme.title(g, font, title, left, top, WIDTH - 2 * Layout.WORDS - ITEMS - Layout.GAP - SKIP);
        Theme.draw(g, "inset", left + Layout.MARGIN, top + Layout.TOP, WIDE, BOX);
        Component[] heads = {PracticeClient.text("learn"), Component.translatable("siliconics.tour.gate.left"), Component.translatable("siliconics.tour.gate.right")};
        for (int i = 0; i < heads.length; i++) Theme.text(g, font, heads[i], column(i), top + Layout.TOP + Layout.PAD, Theme.DIM);
        if (!((Object) PracticeClient.state() instanceof PracticeClient.State s)) return;
        for (int i = 0; i < Course.ORDER.size(); i++) {
            int which = Course.ORDER.get(i);
            Theme.led(g, s.finished(which) ? Theme.Level.OK : current(which) ? Theme.Level.WARN : Theme.Level.OFF, column(0), row(i) + (Layout.BUTTON - 6) / 2);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
}
