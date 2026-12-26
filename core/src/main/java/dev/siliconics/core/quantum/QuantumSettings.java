package dev.siliconics.core.quantum;

/** {@code mbpsPerQubit} is the speed, in Mb per second, each qubit gives a pair of joined links. */
public record QuantumSettings(long itemsPerPellet, long scanItems, Cost common, Cost uncommon, Cost rare,
        Cost epic, long mbpsPerQubit) {

    public static final QuantumSettings DEFAULT = new QuantumSettings(256, 64, new Cost(4, 1_000_000),
            new Cost(16, 4_000_000), new Cost(64, 16_000_000), new Cost(256, 64_000_000), 1_000);

    public QuantumSettings {
        // At one item per pellet, crushing a made item would pay back the whole of the cheapest cost.
        if (itemsPerPellet < 2) throw new IllegalArgumentException("itemsPerPellet must be at least 2");
        if (scanItems < 1) throw new IllegalArgumentException("scanItems must be at least 1");
    }
}
