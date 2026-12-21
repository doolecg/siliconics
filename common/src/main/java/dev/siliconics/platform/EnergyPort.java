package dev.siliconics.platform;

/** Energy held by a block, in FE. */
public interface EnergyPort {
    long stored();
    long capacity();
    long insert(long amount, boolean commit);
    long extract(long amount, boolean commit);

    /** Moves energy without creating or losing any. */
    static long move(EnergyPort from, EnergyPort to, long max) {
        long n = to.insert(from.extract(max, false), false);
        if (n <= 0) return 0;
        long taken = from.extract(n, true), given = to.insert(taken, true);
        if (given < taken) from.insert(taken - given, true);
        return given;
    }
}
