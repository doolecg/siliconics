package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.List;

/**
 * Codes for colours the game's texts do not have, made like its own: a section sign and one letter, which takes no room when a
 * text is measured. Only {@link Fonts} draws them, so they never leave the mod's own windows.
 */
final class Palette {
    private Palette() {}
    private static final int FIRST = 0xE000, MOST = 0x1000;
    private static final List<Integer> COLOURS = new ArrayList<>();
    static synchronized String code(int rgb) {
        int at = COLOURS.indexOf(rgb);
        if (at < 0) {
            if (COLOURS.size() >= MOST) return Style.nearest(rgb).toString();
            at = COLOURS.size();
            COLOURS.add(rgb);
        }
        return "\u00a7" + (char) (FIRST + at);
    }
    /** The colour behind a letter, or -1. */
    static synchronized int colour(char c) { int at = c - FIRST; return at < 0 || at >= COLOURS.size() ? -1 : COLOURS.get(at); }
}
