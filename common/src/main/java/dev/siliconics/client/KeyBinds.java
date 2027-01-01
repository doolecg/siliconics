package dev.siliconics.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.siliconics.Shortcut;
import dev.siliconics.Siliconics;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.BiPredicate;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** The keys of the mod, listed in one group of the controls, and whether a press is one of them. */
public final class KeyBinds {
    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Siliconics.id("main"));
    /** A loader may know more about a key than the game does, such as the Ctrl or Shift that NeoForge lets a player add to it. */
    public static BiPredicate<KeyMapping, InputConstants.Key> pressed = (mapping, key) -> key.getType() == InputConstants.Type.MOUSE
            ? mapping.matchesMouse(new MouseButtonEvent(0, 0, new MouseButtonInfo(key.getValue(), 0)))
            : mapping.matches(new KeyEvent(key.getValue(), -1, 0));
    private static final Map<Shortcut, KeyMapping> MAPPINGS = new EnumMap<>(Shortcut.class);

    static {
        for (Shortcut s : Shortcut.values()) MAPPINGS.put(s, new Binding(s));
    }

    /** A screen with keys of its own. A loader asks it before a recipe viewer or the game sees a press; true means used up. */
    public interface Shortcuts {
        boolean shortcut(KeyEvent event);
        boolean shortcut(MouseButtonEvent event);
    }

    private KeyBinds() {}

    public static void init() { ClientReg.KEYS.addAll(MAPPINGS.values()); }

    public static KeyMapping of(Shortcut shortcut) { return MAPPINGS.get(shortcut); }

    public static boolean is(Shortcut shortcut, KeyEvent event) { return pressed.test(of(shortcut), InputConstants.getKey(event)); }

    public static boolean is(Shortcut shortcut, MouseButtonEvent event) { return pressed.test(of(shortcut), InputConstants.Type.MOUSE.getOrCreate(event.button())); }

    private static final class Binding extends KeyMapping {
        private final Shortcut shortcut;

        Binding(Shortcut shortcut) {
            super(shortcut.key(), shortcut.mouse ? InputConstants.Type.MOUSE : InputConstants.Type.KEYSYM,
                    shortcut.code == 0 ? InputConstants.UNKNOWN.getValue() : shortcut.code, CATEGORY);
            this.shortcut = shortcut;
        }

        /**
         * The list of controls shows two keys on one button in red. Craft and amount are never asked for in the same place, nor where
         * the game picks a block or a spectator a player, so they do not count as that.
         */
        @Override public boolean same(KeyMapping other) {
            var game = Minecraft.getInstance().options;
            if (meetsNothing(shortcut) && (other == game.keyPickItem || other == game.keySpectatorHotbar || other instanceof Binding b && meetsNothing(b.shortcut))) return false;
            return super.same(other);
        }

        private static boolean meetsNothing(Shortcut s) { return s == Shortcut.CRAFT || s == Shortcut.AMOUNT; }
    }
}
