package dev.siliconics.core.sim;

import dev.siliconics.core.ResKey;
import java.util.Locale;
import java.util.Map;

/**
 * One part as read from a data file. A stat the file does not give is zero.
 * Stats: cores, ghz, gb, units (GPU compute units), gbps (NIC, in Gb), ports, watts (drawn, or supplied
 * for a PSU), cooling (watts removed), qubits, m2 (1 for a drive that needs an M.2 slot) and, on a board,
 * slots.cpu, slots.ram, slots.gpu, slots.nic, slots.psu, slots.cooler, slots.drive, slots.m2, slots.radio
 * and slots.qpu. A board takes parts up to its own tier.
 *
 * @param source what a drive gives without end instead of storing things, or null
 */
public record PartSpec(String id, PartType type, int tier, Map<String, Double> stats, ResKey source) {
    public PartSpec(String id, PartType type, int tier, Map<String, Double> stats) { this(id, type, tier, stats, null); }

    public PartSpec {
        stats = Map.copyOf(stats);
        for (Map.Entry<String, Double> e : stats.entrySet()) {
            if (e.getValue() < 0) throw new IllegalArgumentException(id + " has a negative " + e.getKey());
        }
    }

    public double stat(String name) { return stats.getOrDefault(name, 0.0); }
    public int cores() { return (int) stat("cores"); }
    public double ghz() { return stat("ghz"); }
    public double gb() { return stat("gb"); }
    public int units() { return (int) stat("units"); }
    public double gbps() { return stat("gbps"); }
    public int ports() { return (int) stat("ports"); }
    public double watts() { return stat("watts"); }
    public double cooling() { return stat("cooling"); }
    public int qubits() { return (int) stat("qubits"); }
    public boolean m2() { return stat("m2") > 0; }

    /** Board slots for parts of a type. For drives these are the ordinary bays, not the M.2 slots. */
    public int slots(PartType type) { return (int) stat("slots." + type.name().toLowerCase(Locale.ROOT)); }
    public int m2Slots() { return (int) stat("slots.m2"); }
}
