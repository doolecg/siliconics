package dev.siliconics.core.cable;

/**
 * Cuts the ends of a box at an angle, so that the pieces of a bend meet in a clean mitre. Each end moves along the box's axis by its
 * slope times the distance from the middle, measured along {@code across}. A slope of 0 is a square end. This applies before the turn.
 */
public record Slant(int axis, int across, double middle, double low, double high) {}
