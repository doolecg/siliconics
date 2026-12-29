package dev.siliconics.mc;

/** Anything with words that can be drawn. */
public interface FormattedText {
    String getString();
    /** The words with the game's own colour codes in them. */
    String coded();
    /** The same with the colours only this mod can draw. */
    default String drawn() { return coded(); }
}
