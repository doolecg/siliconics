package dev.siliconics.platform;

/** Energy held by a block, in FE. */
public interface EnergyPort {
    long stored();
    long capacity();
    long insert(long amount, boolean commit);
    long extract(long amount, boolean commit);

    /** Where a loader keeps what it has promised others but not moved yet. All sides of one store share it, or they would promise the same energy twice. */
    final class Held { public Object journal; }
    /** Null for a store that nobody meets at two sides at once. */
    default Held held() { return null; }
    /** Remembers what is stored and gives the way back, or null for a store that cannot go back. For a loader that undoes moves by itself. */
    default Runnable undo() { return null; }

    /** Moves energy without creating or losing any. */
    static long move(EnergyPort from, EnergyPort to, long max) {
        long n = to.insert(from.extract(max, false), false);
        if (n <= 0) return 0;
        long taken = from.extract(n, true), given = to.insert(taken, true);
        if (given < taken) from.insert(taken - given, true);
        return given;
    }
}
