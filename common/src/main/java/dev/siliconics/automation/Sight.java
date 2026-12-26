package dev.siliconics.automation;

/** What a world card watches in front of its plate. The card keeps the number of one, counted from 1, as its amount. */
public enum Sight {
    BLOCK, LEVEL, GROWN, CHANGE, CREATURES, PLAYERS, ITEMS;

    public static Sight of(CardSettings settings) { return values()[(int) Math.min(values().length, settings.amount()) - 1]; }
    public long next() { return (ordinal() + 1) % values().length + 1; }
    /** Whether the samples of the card choose what counts. */
    public boolean filtered() { return this == BLOCK || this == CHANGE || this == ITEMS; }
}
