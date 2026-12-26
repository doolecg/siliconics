package dev.siliconics.mc;

import org.lwjgl.glfw.GLFW;

/** A key press, as newer lines hand it to screens. */
public record KeyEvent(int key, int scancode, int modifiers) {
    public boolean isEscape() { return key == GLFW.GLFW_KEY_ESCAPE; }
    public boolean isConfirmation() { return key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER; }
    public boolean isSelection() { return key == GLFW.GLFW_KEY_SPACE || isConfirmation(); }
    public boolean isUp() { return key == GLFW.GLFW_KEY_UP; }
    public boolean isDown() { return key == GLFW.GLFW_KEY_DOWN; }
    public boolean hasShiftDown() { return (modifiers & GLFW.GLFW_MOD_SHIFT) != 0; }
    public boolean hasControlDown() { return (modifiers & GLFW.GLFW_MOD_CONTROL) != 0; }
}
