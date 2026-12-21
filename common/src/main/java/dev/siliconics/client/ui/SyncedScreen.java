package dev.siliconics.client.ui;

import dev.siliconics.Text;
import dev.siliconics.mc.MouseButtonEvent;
import dev.siliconics.menu.SyncedMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;

/**
 * Base of every screen: a steel window with a title bar, status lights at the right of it, tabs on its left edge and an optional
 * drawer at its right edge. Subclasses draw in window coordinates, so 0, 0 is the top left corner of the window.
 */
public abstract class SyncedScreen<M extends SyncedMenu> extends AbstractContainerScreen<M> {
    /** A status light. Hovering shows its name and figures and clicking it opens the drawer, if the screen has one. */
    protected record Light(Component label, Supplier<Theme.Level> level, Supplier<List<Component>> figures) {}
    protected static final int TITLE = 20, DRAWER = 118;
    private static final int LIGHT = 9;

    private final List<Light> lights = new ArrayList<>();
    private final List<UiButton> buttons = new ArrayList<>();
    protected boolean drawerOpen;
    /** Returns from a screen to the one it was opened from. */
    public static Consumer<SyncedMenu> back = menu -> {};
    private int tabs;

    protected SyncedScreen(M menu, Inventory inventory, Component title, int width, int height) {
        super(menu, inventory, title);
        imageWidth = width;
        imageHeight = height;
    }

    // The container checks shortcuts after a text widget declines the key press.
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        GuiEventListener focused = getFocused();
        if (focused != null && typing(focused) && keyCode != GLFW.GLFW_KEY_ESCAPE) {
            focused.keyPressed(keyCode, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Whether the focused widget handles keys as text input. */
    protected boolean typing(GuiEventListener focused) { return focused instanceof EditBox box && box.canConsumeInput(); }

    /** Adds buttons, tabs and text boxes. Called each time the window is sized. */
    protected void build() {}
    /** Draws what lies under the items in the slots. */
    protected abstract void draw(GuiGraphicsExtractor g, int mouseX, int mouseY);
    /** Draws what lies over the slots, and tooltips. */
    protected void drawOver(GuiGraphicsExtractor g, int mouseX, int mouseY) {}
    /** Draws the inside of the drawer. Its top left corner is 0, 0 and it is {@link #DRAWER} wide. */
    protected void drawDrawer(GuiGraphicsExtractor g) {}
    /** 0 for a screen without a drawer. */
    protected int drawerHeight() { return 0; }
    protected Component heading() { return title; }

    @Override protected final void init() {
        super.init();
        if (drawerOpen) {
            leftPos = Math.max(0, Math.min(leftPos, width - imageWidth - DRAWER + 2));
        }
        lights.clear();
        buttons.clear();
        tabs = 0;
        build();
        tab(tabs, Text.of("rack.back"), () -> back.accept(menu)).shown(() -> menu.back);
    }

    protected final void light(Component label, Supplier<Theme.Level> level, Supplier<List<Component>> figures) { lights.add(new Light(label, level, figures)); }
    /** Adds a button at a place in the window. */
    protected final UiButton button(int x, int y, int w, int h, Component label, Runnable press) {
        UiButton b = new UiButton(leftPos + x, topPos + y, w, h, label, press);
        buttons.add(b);
        return addRenderableWidget(b);
    }
    protected interface Step { long by(boolean big); }

    /** Four buttons, 86 wide in all, that lower and raise a number by a small or a large step. */
    protected final void stepper(int x, int y, LongSupplier value, Step step, LongConsumer set, BooleanSupplier shown) {
        String[] signs = {"--", "-", "+", "++"};
        for (int i = 0; i < 4; i++) {
            boolean big = i == 0 || i == 3;
            int direction = i < 2 ? -1 : 1;
            button(x + i * 22, y, 20, 14, Component.literal(signs[i]), () -> set.accept(value.getAsLong() + direction * step.by(big))).shown(shown)
                    .tip(() -> List.of(Component.literal((direction < 0 ? "-" : "+") + step.by(big))));
        }
    }
    private boolean emptying;
    /** The two numbers of a store: which is filled first and which is emptied first. The button, 94 wide, says which one the steps change. */
    protected final void priorities(int x, int steps, int y, LongSupplier fill, LongSupplier take, LongConsumer setFill, LongConsumer setTake, BooleanSupplier shown) {
        button(x, y, Math.min(94, steps - x - 4), 14, Component.empty(), () -> emptying = !emptying)
                .label(() -> Text.of(emptying ? "storage.take" : "storage.fill", (emptying ? take : fill).getAsLong()))
                .tip(() -> List.of(Text.of(emptying ? "storage.take.tip" : "storage.fill.tip"), Text.of("storage.other", Text.of(emptying ? "storage.fill" : "storage.take", (emptying ? fill : take).getAsLong()))))
                .shown(shown);
        stepper(steps, y, () -> (emptying ? take : fill).getAsLong(), big -> big ? 10 : 1, to -> (emptying ? setTake : setFill).accept(to), shown);
    }
    /** A tab that chooses the side a machine pushes its products out at. */
    protected final void ejector(int row, Supplier<@Nullable Direction> side, Runnable next) {
        tab(row, Text.of("machine.eject", Text.of("plate.side.down")), next).on(() -> side.get() != null)
                .label(() -> Text.of("machine.eject", Text.of(side.get() == null ? "machine.eject.off" : "plate.side." + side.get().getName())))
                .tip(() -> List.of(Text.of("machine.eject.tip")));
    }
    /** Adds a tab on the left edge. {@code row} 0 is the highest. */
    protected final UiButton tab(int row, Component label, Runnable press) {
        int w = Math.max(24, font.width(label) + 8);
        tabs = Math.max(tabs, row + 1);
        return button(-w + 2, TITLE + 4 + row * 24, w, 22, label, press).tab();
    }
    /** True while the pointer is in this part of the window. */
    protected final boolean over(int x, int y, int w, int h) { return isHovering(x, y, w, h); }
    private boolean isHovering(int x, int y, int w, int h) {
        var window = minecraft.getWindow();
        double mx = minecraft.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth() - leftPos,
                my = minecraft.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight() - topPos;
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
    protected final void tip(GuiGraphicsExtractor g, List<Component> lines) { if (!lines.isEmpty()) g.setComponentTooltipForNextFrame(font, lines, g.mouseX(), g.mouseY()); }

    /** Places on the screen that other windows, such as JEI's item list, must leave free. */
    public List<Rect2i> covered() {
        List<Rect2i> out = new ArrayList<>();
        for (UiButton b : buttons) if (b.visible && (b.getX() < leftPos || b.getRight() > leftPos + imageWidth)) out.add(new Rect2i(b.getX(), b.getY(), b.getWidth(), b.getHeight()));
        if (drawerOpen) out.add(new Rect2i(leftPos + imageWidth - 2, topPos + TITLE + 2, DRAWER, drawerHeight()));
        return out;
    }
    public Rect2i window() { return new Rect2i(leftPos, topPos, imageWidth, imageHeight); }

    @Override public void render(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        super.render(gui, mouseX, mouseY, partialTick);
        renderTooltip(gui, mouseX, mouseY);
    }

    @Override protected final void renderBg(GuiGraphics gui, float partialTick, int mouseX, int mouseY) {
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, mouseX, mouseY);
        for (UiButton b : buttons) b.refresh();
        g.pose().pushMatrix();
        g.pose().translate(leftPos, topPos);
        if (drawerOpen) {
            g.pose().pushMatrix();
            g.pose().translate(imageWidth - 2, TITLE + 2);
            Theme.draw(g, "panel_plain", 0, 0, DRAWER, drawerHeight());
            drawDrawer(g);
            g.pose().popMatrix();
        }
        Theme.draw(g, "panel", 0, 0, imageWidth, imageHeight);
        draw(g, g.mouseX() - leftPos, g.mouseY() - topPos);
        for (Slot s : menu.slots) if (s.isActive()) Theme.slot(g, s.x - 1, s.y - 1);
        g.pose().popMatrix();
    }

    private int lightsLeft() { return imageWidth - 6 - lights.size() * LIGHT; }

    @Override protected void renderLabels(GuiGraphics gui, int mouseX, int mouseY) {
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, mouseX, mouseY);
        int x = lightsLeft();
        Theme.text(g, font, Theme.fit(font, heading(), x - 12), 8, 6, Theme.DARK);
        for (Light l : lights) {
            Theme.led(g, l.level.get(), x, 7);
            if (over(x, 3, LIGHT, 14)) {
                List<Component> lines = new ArrayList<>(l.figures.get());
                lines.addFirst(l.label);
                tip(g, lines);
            }
            x += LIGHT;
        }
        drawOver(g, g.mouseX() - leftPos, g.mouseY() - topPos);
    }

    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        MouseButtonEvent event = new MouseButtonEvent(mouseX, mouseY, button);
        if (drawerHeight() > 0 && !lights.isEmpty() && event.isLeftMouse() && over(lightsLeft(), 3, lights.size() * LIGHT, 14)) {
            drawerOpen = !drawerOpen;
            rebuildWidgets();
            return true;
        }
        // A click anywhere else takes the cursor out of a text box.
        GuiEventListener focused = getFocused();
        if (focused != null && !focused.isMouseOver(event.x(), event.y())) setFocused(null);
        return super.mouseClicked(event.x(), event.y(), event.button());
    }
}
