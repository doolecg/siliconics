package dev.siliconics.core.sim;

/**
 * Server-tunable figures for speed, demand, heat and card timing.
 * Operations are per game tick, RAM is in MB (1 GB = 1,000 MB), speeds are fractions of full speed,
 * temperatures are in degrees Celsius and card delays are in ticks.
 */
public record SimSettings(double operationsPerCoreGhz, double mbPerGb, double mbPerItemType, double mbPerPlan,
        double mbPerPlanStep, double operationsPerCardMove, double operationsPerCraftStep, double minimumSpeed,
        double noComputerSpeed, double throttleFromCelsius, double throttleFullCelsius, double throttledSpeed,
        double joulesPerDegree, double maxCelsius, int cardBusyTicks, int cardIdleTicks) {

    public static final SimSettings DEFAULT = new SimSettings(10, 1_000, 1, 64, 1, 1, 20, 0.05,
            Load.NO_COMPUTER, 85, 100, 0.25, 200, 110, 5, 40);

    public SimSettings {
        if (throttleFullCelsius <= throttleFromCelsius) throw new IllegalArgumentException("Throttle range is empty");
        if (joulesPerDegree <= 0) throw new IllegalArgumentException("joulesPerDegree must be above zero");
        if (cardBusyTicks < 1 || cardIdleTicks < cardBusyTicks) throw new IllegalArgumentException("Bad card delays");
    }
}
