package dev.siliconics.core.radio;

/** Ranges are in blocks, speeds in Mb per second, weather factors are fractions of full speed. */
public record RadioSettings(double basicRange, long basicMbps, double advancedRange, long advancedMbps,
        double rainFactor, double thunderFactor, int relaysPerPlayer) {

    public static final RadioSettings DEFAULT = new RadioSettings(2_000, 1_000, 10_000, 10_000, 0.5, 0.1, 4);
}
