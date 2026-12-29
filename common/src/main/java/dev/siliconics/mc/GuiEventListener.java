package dev.siliconics.mc;

/** Something in a window that takes keys and the mouse. A method answers whether it did something with what it was given. */
public interface GuiEventListener {
    default boolean mouseClicked(double x, double y, int button) { return false; }
    default boolean mouseReleased(double x, double y, int button) { return false; }
    default boolean mouseDragged(double x, double y, int button, double dx, double dy) { return false; }
    default boolean mouseScrolled(double x, double y, double scrollX, double scrollY) { return false; }
    default boolean keyPressed(int key, int scanCode, int modifiers) { return false; }
    default boolean charTyped(char typed, int modifiers) { return false; }
    default boolean isMouseOver(double x, double y) { return false; }
    default void setFocused(boolean on) {}
    default boolean isFocused() { return false; }
}
