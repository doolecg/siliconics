package dev.siliconics.core.clean;

/** What a room is going through: {@code unsuitedPlayers} counts players inside without a clean suit. */
public record Conditions(boolean powered, boolean openSeal, int unsuitedPlayers, boolean dirty) { }
