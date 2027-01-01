package dev.siliconics.automation;

import java.util.Locale;

/** Why a card moved nothing at its last run, kept so that a player can read it. */
public enum Why {
    /** It moved something, or it is a card that only watches and so has nothing to move. */
    WORKED,
    /** Nothing was there to move. */
    NOTHING,
    /** There was something, but the filter lets none of it through. */
    FILTER,
    /** The block or network that was to take it had no room, or would not have it. */
    TARGET_FULL,
    /** A cable between the two was already carrying all it could. */
    LINK_FULL,
    /** No cable joins the two on the card's channel. */
    NO_ROUTE,
    /** There is no block of the kind the card needs in front of the plate. */
    NO_BLOCK,
    /** The owner of the plate may not do this there. */
    NO_RIGHT,
    /** There was no energy to take, or no room for it. */
    NO_POWER,
    /** The network is too slow just now, so the card skipped its turn. */
    SLOW,
    /** The redstone setting of the card keeps it from working. */
    PAUSED,
    /** A recipe asks for a setting, and the machine has nowhere to take it. */
    NO_SETTING;

    public String key() { return "plate.why." + name().toLowerCase(Locale.ROOT); }
    /** Whether it is something a player may want to put right, and not the normal state of a card with nothing to do. */
    public boolean problem() { return this != WORKED && this != NOTHING; }
}
