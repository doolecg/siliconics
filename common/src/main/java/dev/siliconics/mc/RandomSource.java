package dev.siliconics.mc;

import java.util.Random;

/** Chance, from the world's own source or one of its own. */
public final class RandomSource {
    private final Random random;
    public RandomSource(Random random) { this.random = random; }
    public static RandomSource create() { return new RandomSource(new Random()); }
    public static RandomSource create(long seed) { return new RandomSource(new Random(seed)); }
    public Random vanilla() { return random; }
    public int nextInt(int below) { return random.nextInt(below); }
    public float nextFloat() { return random.nextFloat(); }
    public double nextDouble() { return random.nextDouble(); }
    public long nextLong() { return random.nextLong(); }
    public boolean nextBoolean() { return random.nextBoolean(); }
}
