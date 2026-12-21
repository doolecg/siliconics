package dev.siliconics.mc;

import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/** A press or release of a mouse button, as newer lines hand it to screens. 1.21.1 passes the position and button alone. */
public record MouseButtonEvent(double x, double y, int button) {
    public boolean isLeftMouse() { return button == GLFW.GLFW_MOUSE_BUTTON_LEFT; }
    public boolean isRightMouse() { return button == GLFW.GLFW_MOUSE_BUTTON_RIGHT; }
    /** 1.21.1 gives a click no modifier keys, so this asks the keyboard as the click is handled. */
    public boolean hasShiftDown() { return Screen.hasShiftDown(); }
}
