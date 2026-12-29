package dev.siliconics.mc;

import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Keyboard;

/** A key press, as newer lines hand it to screens. The numbers of the keys are those of {@link Keyboard}. */
public record KeyEvent(int key, int scancode, int modifiers) {
    static final int SHIFT = 1, CONTROL = 2;
    static int held() { return (GuiScreen.isShiftKeyDown() ? SHIFT : 0) | (GuiScreen.isCtrlKeyDown() ? CONTROL : 0); }
    public boolean isEscape() { return key == Keyboard.KEY_ESCAPE; }
    public boolean isConfirmation() { return key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER; }
    public boolean isSelection() { return key == Keyboard.KEY_SPACE || isConfirmation(); }
    public boolean isUp() { return key == Keyboard.KEY_UP; }
    public boolean isDown() { return key == Keyboard.KEY_DOWN; }
    public boolean hasShiftDown() { return (modifiers & SHIFT) != 0; }
    public boolean hasControlDown() { return (modifiers & CONTROL) != 0; }
}
