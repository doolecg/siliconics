package dev.siliconics.core;

/** What {@link Math} has only since Java 18 and 21. */
public final class Maths {
    private Maths() {}

    public static int clamp(long value, int min, int max) { return (int) Math.min(max, Math.max(value, min)); }
    public static long clamp(long value, long min, long max) { return Math.min(max, Math.max(value, min)); }
    public static float clamp(float value, float min, float max) { return Math.min(max, Math.max(value, min)); }
    public static double clamp(double value, double min, double max) { return Math.min(max, Math.max(value, min)); }
    public static int ceilDiv(int x, int y) { return -Math.floorDiv(-x, y); }
    public static long ceilDiv(long x, long y) { return -Math.floorDiv(-x, y); }
}
