package dev.siliconics.core.clean;

public final class Cleanliness {
    private Cleanliness() { }

    public static double step(double current, double seconds, Conditions now) {
        return step(current, seconds, now, CleanSettings.DEFAULT);
    }

    /** Cleanliness after {@code seconds}. The filters only gain ground when nothing is wrong. */
    public static double step(double current, double seconds, Conditions now, CleanSettings settings) {
        if (seconds < 0) throw new IllegalArgumentException("Negative time: " + seconds);
        double loss = (now.openSeal() ? settings.openSealPerSecond() : 0)
                + (now.powered() ? 0 : settings.noPowerPerSecond())
                + now.unsuitedPlayers() * settings.unsuitedPerPlayerPerSecond();
        double rate = loss > 0 ? -loss : now.dirty() ? 0 : settings.risePerSecond();
        return Math.max(0, Math.min(100, current + rate * seconds));
    }

    public static boolean clean(double cleanliness) { return clean(cleanliness, CleanSettings.DEFAULT); }

    public static boolean clean(double cleanliness, CleanSettings settings) {
        return cleanliness >= settings.required();
    }
}
