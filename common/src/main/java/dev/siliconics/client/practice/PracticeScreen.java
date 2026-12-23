package dev.siliconics.client.practice;

import dev.siliconics.client.ui.Theme;
import dev.siliconics.client.ui.UiButton;
import dev.siliconics.menu.Layout;
import dev.siliconics.practice.Course;
import dev.siliconics.practice.Practice;
import dev.siliconics.practice.Stations;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The list of chapters, and help for a player who is stuck. Among the example stations it lists those first, and takes the player to one. */
final class PracticeScreen extends Screen {
    private static final int WIDTH = 270, LEFT = Layout.MARGIN, WIDE = WIDTH - 2 * LEFT, ROW = Layout.BUTTON + Layout.SPLIT, START = 70;
    /** The stops on the left of the street, which come first in the list. */
    private static final int BUILD = Stations.STOPS.indexOf("jobs"), COLUMN = (WIDE - 2 * Layout.PAD - Layout.GAP) / 2;
    private int left, top, tall, box;
    private boolean stops;

    PracticeScreen() {
        super(PracticeClient.text("chapters"));
        stops = tour();
    }

    /** Whether the example stations stand there to be visited. */
    private static boolean tour() {
        PracticeClient.State s = PracticeClient.state();
        return s != null && s.course().id().equals(Course.TOUR) && s.phase() == Practice.Phase.DOING;
    }

    @Override protected void init() {
        int rows = stops ? Math.max(BUILD, Stations.STOPS.size() - BUILD) : Course.CHAPTERS.size();
        box = rows * ROW - Layout.SPLIT + 2 * Layout.PAD + (stops ? Layout.LINE : 0);
        int foot = Layout.TOP + box + Layout.GAP;
        tall = foot + Layout.BUTTON + Layout.MARGIN;
        left = (width - WIDTH) / 2;
        top = (height - tall) / 2;
        int y = top + foot;
        if (stops) {
            for (int i = 0; i < Stations.STOPS.size(); i++) {
                int which = i, row = i < BUILD ? i : i - BUILD;
                addRenderableWidget(new UiButton(column(i < BUILD ? 0 : 1), top + Layout.TOP + Layout.PAD + Layout.LINE + row * ROW, COLUMN, Layout.BUTTON, name(i, ""), () -> ask(Practice.VISIT, which)).tip(() -> List.of(name(which, ".sub"))));
            }
            addRenderableWidget(new UiButton(left + LEFT, y, WIDE, Layout.BUTTON, PracticeClient.text("chapters"), () -> show(false)));
            return;
        }
        for (int i = 0; i < Course.CHAPTERS.size(); i++) {
            int which = i;
            addRenderableWidget(new UiButton(left + LEFT + WIDE - Layout.PAD - START, top + Layout.TOP + Layout.PAD + i * ROW, START, Layout.BUTTON, PracticeClient.text("start"), () -> ask(Practice.START, which))
                    .label(() -> PracticeClient.text(current(which) ? "restart" : "start")).tip(() -> List.of(PracticeClient.text("start.tip"))));
        }
        if (tour()) {
            addRenderableWidget(new UiButton(left + LEFT, y, WIDE, Layout.BUTTON, PracticeClient.text("stations"), () -> show(true)));
            return;
        }
        addRenderableWidget(new UiButton(left + LEFT, y, Layout.partWidth(0, 2, WIDE), Layout.BUTTON, PracticeClient.text("items"), () -> ask(Practice.ITEMS, 0)).tip(() -> List.of(PracticeClient.text("items.tip"))));
        addRenderableWidget(new UiButton(left + LEFT + Layout.part(1, 2, WIDE), y, Layout.partWidth(1, 2, WIDE), Layout.BUTTON, PracticeClient.text("skip"), () -> ask(Practice.SKIP, 0)));
    }
    private void show(boolean stops) {
        this.stops = stops;
        rebuildWidgets();
    }
    private int column(int i) { return left + LEFT + Layout.PAD + i * (COLUMN + Layout.GAP); }
    private static Component name(int stop, String part) { return Component.translatable("siliconics.tour.bay." + Stations.STOPS.get(stop) + part); }

    private void ask(int what, int which) {
        PracticeClient.ask(what, which);
        onClose();
    }

    private static boolean current(int chapter) { return PracticeClient.state() instanceof PracticeClient.State s && s.chapter() == chapter; }

    @Override public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        Theme.window(g, left, top, WIDTH, tall, false);
        Theme.title(g, font, stops ? PracticeClient.text("stations") : title, left, top, WIDTH - 2 * Layout.WORDS);
        Theme.draw(g, "inset", left + LEFT, top + Layout.TOP, WIDE, box);
        PracticeClient.State s = PracticeClient.state();
        if (s == null) return;
        if (stops) {
            for (int i = 0; i < 2; i++) Theme.text(g, font, Component.translatable("siliconics.tour.gate." + (i == 0 ? "left" : "right")), column(i), top + Layout.TOP + Layout.PAD, Theme.DIM);
            return;
        }
        for (int i = 0; i < Course.CHAPTERS.size(); i++) {
            int x = left + LEFT + Layout.PAD, y = top + Layout.TOP + Layout.PAD + 3 + i * ROW;
            Theme.led(g, s.finished(i) ? Theme.Level.OK : current(i) ? Theme.Level.WARN : Theme.Level.OFF, x, y + 1);
            Theme.text(g, font, PracticeClient.title(i), x + 6 + Layout.GAP, y, current(i) ? Theme.TEXT : Theme.DIM);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
}
