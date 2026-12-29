package dev.siliconics.mc;

/** One line, ready to draw: a text with the colour codes of the game and of {@link Palette}. */
public record FormattedCharSequence(String coded) {
    public static final FormattedCharSequence EMPTY = new FormattedCharSequence("");
}
