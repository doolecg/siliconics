package dev.siliconics.core.sim;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The totals of an assembled machine. {@code problem} is a translation key saying why it cannot switch on,
 * or null when it can. RAM is in MB, drive space in GB, network speed in Gb, and the three watt figures
 * are what the parts draw, what the power supplies can give and what the coolers remove.
 */
public record MachineStats(String problem, double operationsPerTick, int cores, double ramMb, double driveGb,
        int gpuUnits, double nicGb, int ports, int qubits, double drawWatts, double supplyWatts,
        double coolingWatts) {

    private static final String PROBLEM = "siliconics.problem.";

    public static MachineStats of(List<PartSpec> parts) { return of(parts, SimSettings.DEFAULT); }

    public static MachineStats of(List<PartSpec> parts, SimSettings settings) {
        double operations = 0, ramGb = 0, driveGb = 0, nicGb = 0, draw = 0, supply = 0, cooling = 0;
        int cores = 0, gpuUnits = 0, ports = 0, qubits = 0;
        for (PartSpec p : parts) {
            if (p.type() == PartType.CPU) {
                cores += p.cores();
                operations += p.cores() * p.ghz() * settings.operationsPerCoreGhz();
            }
            if (p.type() == PartType.RAM) ramGb += p.gb();
            if (p.type() == PartType.DRIVE) driveGb += p.gb();
            if (p.type() == PartType.PSU) supply += p.watts();
            else draw += p.watts();
            gpuUnits += p.units();
            nicGb += p.gbps();
            ports += p.ports();
            qubits += p.qubits();
            cooling += p.cooling();
        }
        return new MachineStats(problemWith(parts), operations, cores, ramGb * settings.mbPerGb(), driveGb,
                gpuUnits, nicGb, ports, qubits, draw, supply, cooling);
    }

    public boolean on() { return problem == null; }

    /** What the machine supplies when the power network can give it {@code availableWatts}. */
    public Capacity capacity(double availableWatts) {
        if (!on()) return new Capacity(0, 0, 0);
        return new Capacity(operationsPerTick, ramMb, Math.min(supplyWatts, availableWatts));
    }

    private static String problemWith(List<PartSpec> parts) {
        PartSpec board = null;
        for (PartSpec p : parts) {
            if (p.type() != PartType.BOARD) continue;
            if (board != null) return PROBLEM + "too_many.board";
            board = p;
        }
        if (board == null) return PROBLEM + "no_board";

        Map<PartType, Integer> used = new EnumMap<>(PartType.class);
        int m2 = 0;
        for (PartSpec p : parts) {
            if (p == board) continue;
            if (p.tier() > board.tier()) return PROBLEM + "part_too_new";
            if (p.type() == PartType.DRIVE && p.m2()) {
                if (++m2 > board.m2Slots()) return PROBLEM + "too_many.m2";
            } else if (used.merge(p.type(), 1, Integer::sum) > board.slots(p.type())) {
                return PROBLEM + "too_many." + p.type().name().toLowerCase(Locale.ROOT);
            }
        }
        for (PartType needed : new PartType[] {PartType.CPU, PartType.RAM, PartType.PSU}) {
            if (!used.containsKey(needed)) return PROBLEM + "no_" + needed.name().toLowerCase(Locale.ROOT);
        }
        return null;
    }
}
