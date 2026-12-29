package dev.siliconics.mc;

import org.lwjgl.input.Keyboard;

/** Keys by the numbers 1.12.2 gives them. */
public final class InputConstants {
    private InputConstants() {}
    public static final int KEY_A = Keyboard.KEY_A, KEY_D = Keyboard.KEY_D, KEY_G = Keyboard.KEY_G, KEY_H = Keyboard.KEY_H, KEY_LEFT = Keyboard.KEY_LEFT, KEY_RIGHT = Keyboard.KEY_RIGHT,
            KEY_SPACE = Keyboard.KEY_SPACE, KEY_TAB = Keyboard.KEY_TAB, KEY_BACKSPACE = Keyboard.KEY_BACK, KEY_DELETE = Keyboard.KEY_DELETE, KEY_ESCAPE = Keyboard.KEY_ESCAPE;
    public static final int NONE = Keyboard.KEY_NONE;
    /** A mouse button has a number below zero and is no key. */
    public static boolean isKeyDown(int key) { return key > 0 && key < 256 && Keyboard.isKeyDown(key); }
}
