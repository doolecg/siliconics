package dev.siliconics.terminal;

/** What a terminal has below its list. */
public enum TerminalKind {
    /** Nothing but the list. */
    PLAIN(22),
    /** A grid that crafts with items from the network. */
    CRAFTING(62),
    /** Samples of a recipe, which it writes on recipe sticks. */
    PATTERN(100);

    /** Pixels between the list and the player's inventory. */
    public final int height;

    TerminalKind(int height) { this.height = height; }
}
