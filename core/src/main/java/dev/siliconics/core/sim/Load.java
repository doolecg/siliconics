package dev.siliconics.core.sim;

/** How fast work runs, as a fraction from 0 to 1. A null capacity means no computer is on the network. */
public final class Load {
    public static final double NO_COMPUTER = 0.10;

    private Load() { }

    public static double speed(Capacity have, Demand need) { return speed(have, need, SimSettings.DEFAULT); }

    public static double speed(Capacity have, Demand need, SimSettings settings) {
        if (have == null) return settings.noComputerSpeed();
        if (need.watts() > 0 && have.watts() <= 0) return 0;
        double ratio = Math.min(ratio(have.operations(), need.operations()),
                Math.min(ratio(have.ramMb(), need.ramMb()), ratio(have.watts(), need.watts())));
        return Math.max(settings.minimumSpeed(), Math.min(1, ratio));
    }

    /** Speed with the processor's temperature applied. Heat alone never takes work below the minimum speed. */
    public static double speed(Capacity have, Demand need, double celsius, SimSettings settings) {
        double speed = speed(have, need, settings);
        if (have == null || speed == 0) return speed;
        return Math.max(settings.minimumSpeed(), speed * Heat.factor(celsius, settings));
    }

    static double ratio(double have, double need) {
        return need <= 0 ? 1 : Math.max(0, have) / need;
    }
}
