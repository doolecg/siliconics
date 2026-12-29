package dev.siliconics.mc;

import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;

public final class KeyMapping extends KeyBinding {
    public KeyMapping(String name, int key, String category) { super(name, key, category); }
    public boolean consumeClick() { return isPressed(); }
    public boolean isUnbound() { return getKeyCode() == Keyboard.KEY_NONE; }
    public Component getTranslatedKeyMessage() { return Component.literal(getDisplayName()); }
}
