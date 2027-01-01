package dev.siliconics.client.ui;

import dev.siliconics.client.sound.SoundClient;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.KeyEvent;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** A button in the look of the mod, with words, a picture, or both. */
public final class UiButton extends AbstractWidget {
    private static final int RED = 0xFFEB8F8A;
    private final Runnable press;
    private Supplier<Component> label;
    private @Nullable Supplier<String> icon;
    private BooleanSupplier on = () -> false, usable = () -> true, shown = () -> true, covered = () -> false;
    private Supplier<List<Component>> tip = List::of;
    private enum Shape { PLAIN, TAB, KEY, START, PROGRAM, FLAT }
    private Shape shape = Shape.PLAIN;
    private boolean danger;
    private @Nullable IntSupplier swatch;

    public UiButton(int x, int y, int w, int h, Component label, Runnable press) {
        super(x, y, w, h, label);
        this.label = () -> label;
        this.press = press;
    }

    /** The label can change while the screen is open. */
    public UiButton label(Supplier<Component> label) { this.label = label; return this; }
    /** A 12 x 12 picture from the sheet, drawn instead of the label. The label is still read out. */
    public UiButton icon(Supplier<String> icon) { this.icon = icon; return this; }
    /** Shows the button as chosen while this is true. */
    public UiButton on(BooleanSupplier on) { this.on = on; return this; }
    public UiButton usable(BooleanSupplier usable) { this.usable = usable; return this; }
    public UiButton shown(BooleanSupplier shown) { this.shown = shown; return this; }
    /** While this is true something lies over the button, and the pointer does not reach it. */
    UiButton covered(BooleanSupplier covered) { this.covered = covered; return this; }
    @Override public boolean isHovered() { return super.isHovered() && !covered.getAsBoolean(); }
    public UiButton tip(Supplier<List<Component>> tip) { this.tip = tip; return this; }
    /** Draws it as a tab on the left edge of a window. */
    public UiButton tab() { shape = Shape.TAB; return this; }
    /** Draws it in red, for what cannot be undone. */
    public UiButton danger() { danger = true; return this; }
    /** Draws it as a switch on the side of a computer's case. Its picture has a lit form and one for a switch that is out of use. */
    public UiButton key(Supplier<String> icon) { shape = Shape.KEY; return icon(icon); }
    /** Draws it as the button in the corner of the desktop, with an orange mark at its left end. */
    public UiButton start() { shape = Shape.START; return this; }
    /** Draws it as a program on the desktop: a picture 24 wide and high with the label under it. */
    public UiButton program(Supplier<String> icon) { shape = Shape.PROGRAM; return icon(icon); }
    /** Draws nothing but its picture, which has a second one, {@code _hover}, for under the pointer. */
    public UiButton flat(Supplier<String> icon) { shape = Shape.FLAT; return icon(icon); }
    /** Draws it as the cross in the corner of a program's window. */
    public UiButton cross() { return flat(() -> "close"); }
    /** Draws it as a patch of colour, or as an empty one for 0. */
    public UiButton swatch(IntSupplier colour) { swatch = colour; return this; }

    /** Asks again whether it can be used and is shown, and for its words. */
    public void refresh() { active = usable.getAsBoolean(); visible = shown.getAsBoolean(); setMessage(label.get()); }

    @Override protected void renderWidget(GuiGraphics gui, int mouseX, int mouseY, float partialTick) {
        GuiGraphicsExtractor g = new GuiGraphicsExtractor(gui, mouseX, mouseY);
        // Not every screen refreshes its buttons each tick.
        setMessage(label.get());
        var font = Minecraft.getInstance().font;
        boolean small = getHeight() <= 16 && getWidth() <= 18;
        String state = !active ? "disabled" : on.getAsBoolean() ? "active" : isHoveredOrFocused() ? "hover" : "normal";
        if (swatch != null) {
            swatch(g, swatch.getAsInt());
            return;
        }
        if (shape == Shape.PROGRAM) {
            if (isHoveredOrFocused()) {
                g.fill(getX(), getY(), (getX() + getWidth()), (getY() + getHeight()), 0x28A9B1B9);
                g.outline(getX(), getY(), getWidth(), getHeight(), 0x50A9B1B9);
            }
            Theme.draw(g, icon.get(), getX() + (getWidth() - 24) / 2, getY() + 4);
            Theme.text(g, font, getMessage(), getX() + (getWidth() - font.width(getMessage())) / 2, (getY() + getHeight()) - 12, isHoveredOrFocused() ? 0xFFFFFFFF : Theme.TEXT);
            finish(g);
            return;
        }
        if (shape == Shape.FLAT) {
            Theme.draw(g, icon.get() + (isHoveredOrFocused() ? "_hover" : ""), getX(), getY());
            finish(g);
            return;
        }
        if (shape == Shape.KEY) {
            boolean down = state.equals("active");
            Theme.draw(g, state.equals("normal") ? "key" : "key_" + state, getX(), getY());
            Theme.draw(g, icon.get() + (active ? "" : "_off"), getX() + 2, getY() + (down ? 2 : 1));
            if (down) Theme.draw(g, "key_bar", getX() - 3, getY() + 2);
            finish(g);
            return;
        }
        if (danger && active) state = isHoveredOrFocused() ? "danger_hover" : "danger";
        boolean tab = shape == Shape.TAB, start = shape == Shape.START;
        if (tab) Theme.draw(g, on.getAsBoolean() ? "tab_selected" : "tab_unselected", getX(), getY(), getWidth(), getHeight());
        else Theme.draw(g, small && !danger ? state.equals("normal") ? "small_button" : "small_button_" + state : "button_" + state, getX(), getY(), getWidth(), getHeight());
        int colour = !active ? Theme.MUTED : on.getAsBoolean() ? Theme.GOLD : isHoveredOrFocused() ? 0xFFFFFFFF : danger ? RED : tab ? Theme.DIM : Theme.TEXT;
        if (icon != null) Theme.draw(g, icon.get(), getX() + (getWidth() - 12) / 2, getY() + (getHeight() - 12) / 2);
        else {
            Component text = Theme.fit(font, getMessage(), getWidth() - (small ? 2 : 4));
            Theme.text(g, font, text, getX() + (getWidth() - font.width(text)) / 2 + (start ? 1 : 0), getY() + (getHeight() - 8) / 2, colour);
        }
        if (start) g.fill(getX() + 2, getY() + 2, getX() + 4, (getY() + getHeight()) - 3, Theme.WARN);
        finish(g);
    }

    private void finish(GuiGraphicsExtractor g) {
        List<Component> lines = isHovered() ? tip.get() : List.of();
        if (!lines.isEmpty()) g.setComponentTooltipForNextFrame(Minecraft.getInstance().font, lines, g.mouseX(), g.mouseY());
    }

    private void swatch(GuiGraphicsExtractor g, int colour) {
        int x = getX(), y = getY(), right = (getX() + getWidth()), bottom = (getY() + getHeight());
        g.fill(x, y, right, bottom, on.getAsBoolean() ? Theme.GOLD : isHoveredOrFocused() ? 0xFFFFFFFF : Theme.SLOT);
        g.fill(x + 1, y + 1, right - 1, bottom - 1, colour == 0 ? Theme.SLOT : colour);
        // None is an empty patch with a stroke through it.
        if (colour == 0) for (int i = 1; i < getHeight() - 1; i++) g.fill(right - 2 - (i - 1) * (getWidth() - 2) / (getHeight() - 2), y + i, right - 1 - (i - 1) * (getWidth() - 2) / (getHeight() - 2), y + i + 1, Theme.DIM);
        finish(g);
    }

    @Override public void onClick(double mouseX, double mouseY) { press.run(); }
    @Override public void playDownSound(SoundManager soundManager) { SoundClient.type(); }
    @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        KeyEvent event = new KeyEvent(keyCode, scanCode, modifiers);
        if (!isActive() || !event.isSelection()) return false;
        playDownSound(Minecraft.getInstance().getSoundManager());
        press.run();
        return true;
    }
    @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
}
