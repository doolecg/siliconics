package dev.siliconics.client.terminal;

import dev.siliconics.client.ui.Theme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Buttons drawn by hand, for pages that lie over a whole window. They are collected while drawing and tested on a click. */
final class Pane {
    private record Button(int x, int y, int w, int h, Runnable press) {}

    private final List<Button> buttons = new ArrayList<>();

    void clear() { buttons.clear(); }

    void button(GuiGraphicsExtractor g, Font font, Component label, int x, int y, int w, int mouseX, int mouseY, boolean usable, Runnable press) {
        boolean over = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + 14;
        Theme.draw(g, !usable ? "button_disabled" : over ? "button_hover" : "button_normal", x, y, w, 14);
        Component text = Theme.fit(font, label, w - 4);
        Theme.text(g, font, text, x + (w - font.width(text)) / 2, y + 3, usable ? Theme.TEXT : Theme.DIM);
        if (usable) buttons.add(new Button(x, y, w, 14, press));
    }

    boolean click(double x, double y) {
        for (Button b : buttons) {
            if (x >= b.x && x < b.x + b.w && y >= b.y && y < b.y + b.h) {
                b.press.run();
                return true;
            }
        }
        return false;
    }
}
