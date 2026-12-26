package dev.siliconics.core.radio;

public final class Radio {
    private Radio() { }

    public static long mbps(CardTier card, double blocks, Weather a, Weather b) {
        return mbps(card, blocks, a, b, RadioSettings.DEFAULT);
    }

    /** Link speed in Mb per second, or zero out of range. The dish with the worse weather sets it. */
    public static long mbps(CardTier card, double blocks, Weather a, Weather b, RadioSettings settings) {
        boolean advanced = card == CardTier.ADVANCED;
        if (blocks > (advanced ? settings.advancedRange() : settings.basicRange())) return 0;
        long full = advanced ? settings.advancedMbps() : settings.basicMbps();
        return Math.round(full * Math.min(factor(a, settings), factor(b, settings)));
    }

    /** Whether a player who already has {@code loaded} relays keeping chunks loaded may add one. */
    public static boolean mayLoadRelay(int loaded, RadioSettings settings) {
        return loaded < settings.relaysPerPlayer();
    }

    private static double factor(Weather weather, RadioSettings settings) {
        return switch (weather) {
            case CLEAR -> 1;
            case RAIN -> settings.rainFactor();
            case THUNDER -> settings.thunderFactor();
        };
    }
}
