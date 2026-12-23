package dev.siliconics.terminal;

import dev.siliconics.menu.Layout;

/** What a terminal has below its list. */
public enum TerminalKind {
    /** Nothing but the list. */
    PLAIN(Layout.SLOT),
    /** A grid that crafts with items from the network. */
    CRAFTING(3 * Layout.SLOT),
    /** Samples of a recipe, which it writes on recipe sticks. Under them is a line for what came of it, and the name of the file. */
    PATTERN(3 * Layout.SLOT + Layout.SLOT + Layout.BUTTON);

    /** The height of that part. */
    public final int height;

    TerminalKind(int height) { this.height = height; }
}
