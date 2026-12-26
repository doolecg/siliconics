package dev.siliconics.core.sim;

import java.util.Locale;
import java.util.Optional;

public final class Diagnose {
    private Diagnose() { }

    public static Optional<Advice> worst(Capacity have, Demand need, double celsius) {
        return worst(have, need, celsius, SimSettings.DEFAULT);
    }

    /** The single slowest part, or empty when everything runs at full speed. */
    public static Optional<Advice> worst(Capacity have, Demand need, double celsius, SimSettings settings) {
        if (have == null) return Optional.of(advice(Part.COMPUTER, 0, 0, settings.noComputerSpeed()));
        // Listed in the order that settles a tie.
        Advice[] all = {
            advice(Part.POWER, have.watts(), need.watts(), limit(have.watts(), need.watts(),
                    need.watts() > 0 && have.watts() <= 0 ? 0 : settings.minimumSpeed())),
            advice(Part.CPU, have.operations(), need.operations(),
                    limit(have.operations(), need.operations(), settings.minimumSpeed())),
            advice(Part.RAM, have.ramMb(), need.ramMb(),
                    limit(have.ramMb(), need.ramMb(), settings.minimumSpeed())),
            advice(Part.COOLING, celsius, settings.throttleFromCelsius(), Heat.factor(celsius, settings)),
        };
        Advice worst = null;
        for (Advice a : all) {
            if (a.speed() < 1 && (worst == null || a.speed() < worst.speed())) worst = a;
        }
        return Optional.ofNullable(worst);
    }

    private static double limit(double have, double need, double floor) {
        return Math.max(floor, Math.min(1, Load.ratio(have, need)));
    }

    private static Advice advice(Part part, double have, double need, double speed) {
        return new Advice(part, have, need, speed, "siliconics.advice.add_" + part.name().toLowerCase(Locale.ROOT));
    }
}
