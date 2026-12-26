package dev.siliconics.core.sim;

/** What the work asks for: CPU operations per tick, RAM in MB and power in watts. */
public record Demand(double operations, double ramMb, double watts) {

    /** {@code cardMoves} and {@code craftSteps} are per tick; {@code planSteps} is the total over all plans. */
    public static Demand of(double cardMoves, double craftSteps, long itemTypes, long plans, long planSteps,
            double watts, SimSettings settings) {
        return new Demand(
                cardMoves * settings.operationsPerCardMove() + craftSteps * settings.operationsPerCraftStep(),
                itemTypes * settings.mbPerItemType() + plans * settings.mbPerPlan()
                        + planSteps * settings.mbPerPlanStep(),
                watts);
    }
}
