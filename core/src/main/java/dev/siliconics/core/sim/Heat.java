package dev.siliconics.core.sim;

public final class Heat {
    private Heat() { }

    public static double factor(double celsius) { return factor(celsius, SimSettings.DEFAULT); }

    public static double factor(double celsius, SimSettings settings) {
        double from = settings.throttleFromCelsius(), full = settings.throttleFullCelsius();
        if (celsius <= from) return 1;
        if (celsius >= full) return settings.throttledSpeed();
        return 1 - (celsius - from) / (full - from) * (1 - settings.throttledSpeed());
    }

    public static double step(double celsius, double heatWatts, double coolingWatts, double ambient, double seconds) {
        return step(celsius, heatWatts, coolingWatts, ambient, seconds, SimSettings.DEFAULT);
    }

    /** Temperature after {@code seconds}, kept between the room's temperature and the settings' ceiling. */
    public static double step(double celsius, double heatWatts, double coolingWatts, double ambient, double seconds,
            SimSettings settings) {
        if (seconds < 0) throw new IllegalArgumentException("Negative time: " + seconds);
        double next = celsius + (heatWatts - coolingWatts) * seconds / settings.joulesPerDegree();
        // The ceiling stops a badly cooled machine storing hours of heat that it would then have to shed.
        return Math.max(ambient, Math.min(settings.maxCelsius(), next));
    }
}
