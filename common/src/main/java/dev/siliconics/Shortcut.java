package dev.siliconics;

import com.mojang.blaze3d.platform.InputConstants;

/**
 * Every key of the mod that players can change: its name in their settings and how it starts. It lies apart from the class of the
 * client that makes the keys, so that the test server, which has no keys, can read it.
 */
public enum Shortcut {
    GUIDE("guide"), GUIDE_ITEM("guide_item", false, InputConstants.KEY_G), PORTABLE_TERMINAL("portable_terminal"),
    PRACTICE("practice", false, InputConstants.KEY_H), SILENCE("silence"),
    CRAFT("craft", true, InputConstants.MOUSE_BUTTON_MIDDLE), AMOUNT("amount", true, InputConstants.MOUSE_BUTTON_MIDDLE), KEEP("keep"),
    SEARCH("search"), JOBS("jobs"), FILES("files"), GRID_TO_STORAGE("grid_to_storage"), GRID_TO_BAG("grid_to_bag"), WRITE("write"), SCALE("scale");

    public final String id;
    /** Whether {@link #code} is a mouse button. */
    public final boolean mouse;
    /** The key or button it starts as, or 0 for none. */
    public final int code;

    Shortcut(String id) { this(id, false, 0); }

    Shortcut(String id, boolean mouse, int code) {
        this.id = id;
        this.mouse = mouse;
        this.code = code;
    }

    /** What its name is looked up under, and what the player's settings keep it as. */
    public String key() { return "key." + Siliconics.ID + "." + id; }
}
