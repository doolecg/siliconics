package dev.siliconics.network;

import dev.siliconics.Config;
import dev.siliconics.core.sim.SimSettings;
import dev.siliconics.core.storage.FailureMode;
import dev.siliconics.core.storage.StorageSettings;

/** Server settings for the figures that the core rules use. */
public final class Balance {
    private static final SimSettings S = SimSettings.DEFAULT;
    private static final StorageSettings D = StorageSettings.DEFAULTS;

    private static Config.Option<Double> sim(String name, double standard, String comment) { return Config.number("computer." + name, standard, 0, 1_000_000, comment); }

    private static final Config.Option<Double>
            CORE = sim("operationsPerCoreGhz", S.operationsPerCoreGhz(), "CPU operations per tick for each core and GHz."),
            TYPE = sim("mbPerItemType", S.mbPerItemType(), "RAM in MB for each different item in the network."),
            PLAN = sim("mbPerPlan", S.mbPerPlan(), "RAM in MB for each craft job."),
            STEP = sim("mbPerPlanStep", S.mbPerPlanStep(), "RAM in MB for each different recipe in a craft job."),
            MOVE = sim("operationsPerCardMove", S.operationsPerCardMove(), "CPU operations for each item a card moves."),
            CRAFT = sim("operationsPerCraftStep", S.operationsPerCraftStep(), "CPU operations for each recipe run."),
            LEAST = Config.number("computer.minimumSpeed", S.minimumSpeed(), 0.001, 1, "Work never drops below this part of full speed."),
            NONE = Config.number("computer.noComputerSpeed", S.noComputerSpeed(), 0.001, 1, "Speed of cards on a network without a computer."),
            HOT = Config.number("computer.throttleFromCelsius", S.throttleFromCelsius(), 21, 1_000, "A CPU slows down above this temperature."),
            HOTTEST = Config.number("computer.throttleFullCelsius", S.throttleFullCelsius(), 22, 1_001, "A CPU is slowest at this temperature. It must be above throttleFromCelsius."),
            HOT_SPEED = Config.number("computer.throttledSpeed", S.throttledSpeed(), 0.001, 1, "Speed of a CPU at throttleFullCelsius.");
    private static final Config.Option<Integer>
            BUSY = Config.number("cards.busyTicks", S.cardBusyTicks(), 1, 1_000, "Ticks between two runs of a card that has work."),
            IDLE = Config.number("cards.idleTicks", S.cardIdleTicks(), 1, 10_000, "Ticks between two runs of a card that has found no work for a while.");

    private static final Config.Option<FailureMode> MODE = Config.choice("storage.driveFailure", D.mode(), "OFF: drives never fail. RECOVERABLE: a failed drive keeps its items until it is repaired. PERMANENT: the items are lost, apart from a part the recovery bench can save.");
    private static final Config.Option<Double>
            SALVAGE = Config.number("storage.salvageFraction", D.salvageFraction(), 0, 1, "Part of each lost item type the recovery bench can save when failure is PERMANENT."),
            WORN = Config.number("storage.wornBelow", D.wornBelow(), 0, 1, "A drive shows as worn below this health."),
            STRESS = Config.number("storage.rebuildStress", D.rebuildStress(), 0, 1_000, "Extra wear on the other RAID 5 drives during a rebuild.");

    private Balance() {}

    /** Loads this class, so its settings exist before the config file is built. */
    public static void register() {}

    public static SimSettings sim() {
        double hottest = Math.max(HOT.get() + 1, HOTTEST.get());
        return new SimSettings(CORE.get(), S.mbPerGb(), TYPE.get(), PLAN.get(), STEP.get(), MOVE.get(), CRAFT.get(), LEAST.get(), NONE.get(),
                HOT.get(), hottest, HOT_SPEED.get(), S.joulesPerDegree(), Math.max(hottest + 10, S.maxCelsius()), BUSY.get(), Math.max(BUSY.get(), IDLE.get()));
    }

    public static StorageSettings storage() { return new StorageSettings(MODE.get(), SALVAGE.get(), WORN.get(), D.enduranceSpread(), STRESS.get()); }
}
