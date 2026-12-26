package dev.siliconics.core.radio;

/** The weather at one dish. */
public enum Weather {
    CLEAR, RAIN, THUNDER;

    /** A dry biome sees no rain or storm, whatever the rest of the world has. */
    public static Weather at(boolean raining, boolean thundering, boolean dryBiome) {
        if (dryBiome || !raining && !thundering) return CLEAR;
        return thundering ? THUNDER : RAIN;
    }
}
