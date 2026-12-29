package dev.siliconics.client;

import dev.siliconics.computer.DesktopMenu;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.mc.MouseButtonEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;

/**
 * A program of the desktop. Its window belongs to {@link DesktopScreen}, which says where the inside of it is: {@link #x} and
 * {@link #y} count from the corner of the computer's window, as everything on a screen does.
 */
abstract class App {
    protected final DesktopScreen os;
    protected final DesktopMenu menu;
    protected final FontRenderer font;
    protected int x, y, w, h;

    App(DesktopScreen os) {
        this.os = os;
        menu = os.getMenu();
        font = Minecraft.getMinecraft().fontRenderer;
    }

    /** Adds the buttons and fields. Called each time the window is laid out. */
    abstract void build();
    abstract void draw(GuiGraphicsExtractor g, int mouseX, int mouseY);
    /** Draws what lies over the buttons, and tooltips. */
    void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {}
    /** What the title bar says at its right end. */
    Component figure() { return Component.empty(); }
    void tick() {}
    /** Called before the program or the whole screen closes. */
    void leave() {}

    // Keys and the mouse, before anything else on the screen gets them. True if the program took them. Places on the screen, not in the window.
    boolean clicked(MouseButtonEvent event) { return false; }
    /** After a button or field took a click. */
    void clickedElsewhere() {}
    boolean dragged(double dx, double dy) { return false; }
    void released() {}
    boolean scrolled(double x, double y, double scrollX, double scrollY) { return false; }
    boolean key(KeyEvent event) { return false; }
}
