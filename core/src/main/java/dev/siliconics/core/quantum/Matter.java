package dev.siliconics.core.quantum;

public final class Matter {
    /** No setting or pack file may price an item below this. */
    public static final Cost FLOOR = new Cost(1, 1_000_000);
    /** Items in a storage block. */
    private static final int PACKED = 9;

    private Matter() { }

    public static Cost cost(Rarity rarity, QuantumSettings settings) {
        return floored(switch (rarity) {
            case COMMON -> settings.common();
            case UNCOMMON -> settings.uncommon();
            case RARE -> settings.rare();
            case EPIC -> settings.epic();
        });
    }

    /** {@code pack} is the cost a data pack gives this item, or null when it gives none. */
    public static Cost cost(Rarity rarity, Cost pack, QuantumSettings settings) { return cost(rarity, pack, false, settings); }

    /** {@code packed} is whether it is a storage block. Without a cost of its own it costs as much as the nine items it is made of. */
    public static Cost cost(Rarity rarity, Cost pack, boolean packed, QuantumSettings settings) {
        if (pack != null) return floored(pack);
        Cost one = cost(rarity, settings);
        return packed ? new Cost(Math.multiplyExact(one.pellets(), PACKED), Math.multiplyExact(one.fe(), PACKED)) : one;
    }

    /** Pellets the condenser makes from this many items. */
    public static long pellets(long items, QuantumSettings settings) { return items / settings.itemsPerPellet(); }

    /** Items the condenser keeps towards the next pellet. */
    public static long leftover(long items, QuantumSettings settings) { return items % settings.itemsPerPellet(); }

    public static boolean canScan(long held, QuantumSettings settings) { return held >= settings.scanItems(); }

    /**
     * Whether an item may be made at all. {@code tagged} is the {@code siliconics:not_makeable} tag;
     * things that hold items or carry custom data are banned whatever the pack says.
     */
    public static boolean makeable(boolean tagged, boolean holdsItems, boolean hasData) {
        return !tagged && !holdsItems && !hasData;
    }

    private static Cost floored(Cost cost) {
        return new Cost(Math.max(FLOOR.pellets(), cost.pellets()), Math.max(FLOOR.fe(), cost.fe()));
    }
}
