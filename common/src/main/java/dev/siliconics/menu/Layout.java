package dev.siliconics.menu;

/** The sizes every window keeps to, so that all of them line up in the same way. Menus need them too, because they place the slots. */
public final class Layout {
    private Layout() {}

    /** From the left, right and lower edge of a window to its boxes, slots and buttons. What has no box round it, such as words, starts at {@link #WORDS}. */
    public static final int MARGIN = 7, WORDS = 8;
    /** Where the inside of a window starts under its title bar. It leaves as much of the casing free as the margin does at the sides. */
    public static final int TOP = 24;
    /** Between two boxes, rows or groups, as between the hotbar and the rest of the inventory. {@link #SPLIT} is between two buttons of one group. */
    public static final int GAP = 4, SPLIT = 2;
    /** From the edge of a sunken box to what is in it. */
    public static final int PAD = 5;
    /** Heights of a button or field with words, a button with a picture, a button in a dense grid, a box with one line of status, a tab and a line of words. */
    public static final int BUTTON = 14, ICON = 16, DENSE = 12, STATUS = 18, TAB = 22, LINE = 11;
    /** A slot with its border, the width of nine of them, and the height of a gauge. */
    public static final int SLOT = 18, NINE = 9 * SLOT, GAUGE = 54;

    /** The strip with the module slots of a machine: how far it reaches out of the window, where it starts, how high it is, and its slots in it. */
    public static final int UPGRADES_WIDE = 27, UPGRADES_Y = 22, UPGRADES_IN = 3, UPGRADES_PAD = 6, UPGRADES_HIGH = 2 * UPGRADES_PAD + 4 * SLOT;

    /** How much of the game's window a computer and the guidebook take up, for its width or its height. */
    public static int share(int window) { return Math.round(window * 0.8f); }
    /** How high a sunken box with so many lines of words is. */
    public static int note(int lines) { return STATUS + (lines - 1) * LINE; }
    /** Where button {@code i} of a row of {@code n} starts, when together they fill {@code width}. The next one starts {@link #SPLIT} after its end. */
    public static int part(int i, int n, int width) { return i * (width + SPLIT) / n; }
    public static int partWidth(int i, int n, int width) { return part(i + 1, n, width) - SPLIT - part(i, n, width); }

    /** Where the items of the player's inventory start, for a window of this width. */
    public static int playerX(int width) { return (width - NINE) / 2 + 1; }
    /** Where they start under a machine whose lowest part ends at {@code foot}. */
    public static int playerY(int foot) { return foot + GAP + 1; }
    /** How high a window is whose inventory starts at {@code playerY}. */
    public static int height(int playerY) { return playerY + 75 + MARGIN; }
}
