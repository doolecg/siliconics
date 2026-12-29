package dev.siliconics.mc;

import net.minecraft.client.gui.GuiScreen;

/** A press or release of a mouse button, as newer lines hand it to screens. 1.12.2 passes the position and button alone. */
public record MouseButtonEvent(double x, double y, int button) {
    public boolean isLeftMouse() { return button == 0; }
    public boolean isRightMouse() { return button == 1; }
    /** 1.12.2 gives a click no modifier keys, so this asks the keyboard as the click is handled. */
    public boolean hasShiftDown() { return GuiScreen.isShiftKeyDown(); }
}
