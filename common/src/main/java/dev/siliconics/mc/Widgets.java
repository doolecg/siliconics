package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiScreen;
import org.jspecify.annotations.Nullable;
import org.lwjgl.input.Keyboard;

/** The things in one window: which of them has the keys, and who gets the mouse. */
final class Widgets {
    final List<GuiEventListener> children = new ArrayList<>();
    private @Nullable GuiEventListener focused;
    private boolean dragging;
    private double lastX, lastY;

    void clear() { children.clear(); focus(null); dragging = false; }
    @Nullable GuiEventListener focused() { return focused; }
    void focus(@Nullable GuiEventListener to) {
        if (focused == to) { if (to != null) to.setFocused(true); return; }
        if (focused != null) focused.setFocused(false);
        focused = to;
        if (to != null) to.setFocused(true);
    }
    void draw(GuiGraphics g, int mouseX, int mouseY, float partialTick) { for (GuiEventListener c : List.copyOf(children)) if (c instanceof AbstractWidget w) w.render(g, mouseX, mouseY, partialTick); }

    boolean clicked(double x, double y, int button) {
        lastX = x;
        lastY = y;
        for (GuiEventListener c : List.copyOf(children)) {
            if (!c.mouseClicked(x, y, button)) continue;
            // A click may have laid out the window anew, and what was clicked is gone then.
            if (children.contains(c)) focus(c);
            dragging = button == 0;
            return true;
        }
        return false;
    }
    boolean released(double x, double y, int button) {
        dragging = false;
        GuiEventListener at = at(x, y);
        return at != null && at.mouseReleased(x, y, button);
    }
    /** How far the mouse went since it was last asked. */
    double[] moved(double x, double y) {
        double[] by = {x - lastX, y - lastY};
        lastX = x;
        lastY = y;
        return by;
    }
    boolean dragged(double x, double y, int button, double dx, double dy) { return focused != null && dragging && button == 0 && focused.mouseDragged(x, y, button, dx, dy); }
    boolean scrolled(double x, double y, double byX, double byY) { GuiEventListener at = at(x, y); return at != null && at.mouseScrolled(x, y, byX, byY); }
    private @Nullable GuiEventListener at(double x, double y) {
        for (GuiEventListener c : children) if (c.isMouseOver(x, y)) return c;
        return null;
    }
    boolean key(int key, int modifiers) {
        if (focused != null && focused.keyPressed(key, 0, modifiers)) return true;
        if (key != Keyboard.KEY_TAB) return false;
        List<GuiEventListener> open = children.stream().filter(c -> !(c instanceof AbstractWidget w) || w.isActive()).toList();
        if (open.isEmpty()) return false;
        int now = open.indexOf(focused), way = GuiScreen.isShiftKeyDown() ? -1 : 1;
        focus(open.get(now < 0 ? way > 0 ? 0 : open.size() - 1 : Math.floorMod(now + way, open.size())));
        return true;
    }
    boolean typed(char c, int modifiers) { return focused != null && focused.charTyped(c, modifiers); }
}
