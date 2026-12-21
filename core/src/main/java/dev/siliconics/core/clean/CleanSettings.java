package dev.siliconics.core.clean;

/**
 * Cleanliness runs from 0 to 100 and the rates are points per second. Room sides are outer sizes in blocks
 * and must be odd, so the controller has a centre to sit in.
 */
public record CleanSettings(double required, double risePerSecond, double openSealPerSecond,
        double noPowerPerSecond, double unsuitedPerPlayerPerSecond, int minSide, int maxSide) {

    public static final CleanSettings DEFAULT = new CleanSettings(90, 1, 5, 2, 1, 5, 15);

    public CleanSettings {
        if (minSide < 3 || maxSide < minSide || minSide % 2 == 0) {
            throw new IllegalArgumentException("Room sides must start at an odd size of 3 or more");
        }
    }
}
