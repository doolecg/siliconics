package dev.siliconics.client.practice;

import dev.siliconics.client.ui.Theme;
import dev.siliconics.client.ui.UiButton;
import dev.siliconics.practice.Course;
import dev.siliconics.practice.Practice;
import java.util.List;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/** The list of chapters, and help for a player who is stuck. */
final class PracticeScreen extends Screen {
    private static final int WIDTH = 270, ROW = 20;
    private int left, top, tall;

    PracticeScreen() { super(PracticeClient.text("chapters")); }

    @Override protected void init() {
        tall = 56 + Course.CHAPTERS.size() * ROW;
        left = (width - WIDTH) / 2;
        top = (height - tall) / 2;
        for (int i = 0; i < Course.CHAPTERS.size(); i++) {
            int which = i;
            addRenderableWidget(new UiButton(left + WIDTH - 82, top + 25 + i * ROW, 70, 16, PracticeClient.text("start"), () -> ask(Practice.START, which))
                    .label(() -> PracticeClient.text(current(which) ? "restart" : "start")).tip(() -> List.of(PracticeClient.text("start.tip"))));
        }
        int y = top + tall - 24, w = (WIDTH - 20) / 2;
        addRenderableWidget(new UiButton(left + 8, y, w, 16, PracticeClient.text("items"), () -> ask(Practice.ITEMS, 0)).tip(() -> List.of(PracticeClient.text("items.tip"))));
        addRenderableWidget(new UiButton(left + 12 + w, y, w, 16, PracticeClient.text("skip"), () -> ask(Practice.SKIP, 0)));
    }

    private void ask(int what, int which) {
        PracticeClient.ask(what, which);
        onClose();
    }

    private static boolean current(int chapter) { return PracticeClient.state() instanceof PracticeClient.State s && s.chapter() == chapter; }

    @Override public void renderBackground(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(gui, mouseX, mouseY, partialTick);
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, mouseX, mouseY);
        Theme.draw(g, "panel", left, top, WIDTH, tall);
        Theme.text(g, font, title, left + 8, top + 7, Theme.DARK);
        Theme.draw(g, "inset", left + 8, top + 20, WIDTH - 16, Course.CHAPTERS.size() * ROW + 6);
        PracticeClient.State s = PracticeClient.state();
        if (s == null) return;
        for (int i = 0; i < Course.CHAPTERS.size(); i++) {
            int y = top + 29 + i * ROW;
            Theme.led(g, s.finished(i) ? Theme.Level.OK : current(i) ? Theme.Level.WARN : Theme.Level.OFF, left + 15, y);
            Theme.text(g, font, PracticeClient.title(i), left + 28, y, current(i) ? Theme.TEXT : Theme.DIM);
        }
    }

    @Override public boolean isPauseScreen() { return false; }
}
