package dev.siliconics.core.sound;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** The rules for the sounds of blocks: which may play, and how loud and high a loop is, how it drifts, fades and moves, and its small sounds. */
public final class Hums {
    /** A block that wants to be heard. {@code distance} and {@code range} are in blocks. */
    public record Wish<K>(K key, double distance, double range) {}

    private static final int STEPS = 4;
    /** Shares by which a block's own pitch, its slow pitch drift and its slow volume drift reach away. */
    private static final double OFFSET = 0.03, WOBBLE = 0.015, SWELL = 0.15;
    /** Ticks of the slow waves. They do not line up, so their sum does not come round again for hours. */
    private static final int[] VOLUME_WAVES = {347, 557, 911}, PITCH_WAVES = {443, 719, 1201};
    /** Ticks between two small sounds of one block: 6 to 40 seconds. */
    private static final int SHORTEST_GAP = 120, LONGEST_GAP = 800;
    /** Share of the way to the next block that a loop goes in a tick, and the blocks beyond which it jumps. */
    private static final double GLIDE = 0.2, LEAP = 40;

    private Hums() {}

    /**
     * The sounds that may play: those within hearing, nearest first, at most {@code max} of them. Of each kind only the nearest is
     * heard, because the same sound from many blocks at once is noise. Of two as near as each other it is the first in the list.
     */
    public static <K> List<K> nearest(List<Wish<K>> wishes, int max, Function<K, ?> kind) {
        List<Wish<K>> heard = new ArrayList<>(wishes);
        heard.removeIf(w -> w.distance() > w.range());
        heard.sort(Comparator.comparingDouble(Wish::distance));
        Set<Object> taken = new HashSet<>();
        return heard.stream().map(Wish::key).filter(k -> taken.add(kind.apply(k))).limit(Math.max(0, max)).toList();
    }

    /** One tick of a fade from {@code now} towards {@code target}, moving at most {@code step}. */
    public static float fade(float now, float target, float step) {
        return now < target ? Math.min(target, now + step) : Math.max(target, now - step);
    }
    /** One tick of a loop's way to another block, along one axis. What is too far off to be on the same walk is reached at once. */
    public static double glide(double now, double target) {
        double way = target - now;
        return Math.abs(way) > LEAP || Math.abs(way) < 0.01 ? target : now + way * GLIDE;
    }

    private static double within(double load) { return Math.max(0, Math.min(1, load)); }
    /** Volume from 0 to 1 of a loop at a load of 0 to 1. */
    public static float volume(double load) { return (float) (0.55 + 0.45 * within(load)); }
    /** Pitch of a loop at a load of 0 to 1. */
    public static float pitch(double load) { return (float) (0.9 + 0.25 * within(load)); }

    /** What a block's volume is multiplied by at this tick: slowly up and down, never above 1. {@code seed} is the block's own. */
    public static float swell(long seed, long tick) { return (float) (1 - SWELL * (1 - waves(seed, tick, VOLUME_WAVES, 1))); }
    /** What a block's pitch is multiplied by at this tick: its own fixed offset and a slow drift around it. */
    public static float wobble(long seed, long tick) {
        return (float) ((1 + OFFSET * (2 * unit(seed, 0) - 1)) * (1 + WOBBLE * waves(seed, tick, PITCH_WAVES, 4)));
    }
    /** Ticks until a block's next small sound, from a random number of 0 to 1. */
    public static int gap(double random) { return SHORTEST_GAP + (int) (within(random) * (LONGEST_GAP - SHORTEST_GAP)); }

    /** -1 to 1. Each block stretches and shifts the waves its own way, so that two never stay in step. */
    private static double waves(long seed, long tick, int[] periods, int salt) {
        double sum = 0;
        for (int i = 0; i < periods.length; i++) {
            double period = periods[i] * (0.85 + 0.3 * unit(seed, salt + 2 * i + 7));
            sum += Math.sin(2 * Math.PI * (tick / period + unit(seed, salt + 2 * i + 8)));
        }
        return sum / periods.length;
    }
    /** A fixed number of 0 to 1 for a seed. Mixed well, because seeds of neighbouring blocks are close together. */
    private static double unit(long seed, int salt) {
        long z = seed + (salt + 1) * 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return ((z ^ (z >>> 31)) >>> 11) * 0x1p-53;
    }

    /**
     * The load to tell clients, in quarters from 0 to 4. It only moves when the load has gone clearly past the step sent before,
     * so that a load that wavers between two steps is not sent again and again.
     */
    public static int step(int sent, double load) {
        double exact = within(load) * STEPS;
        return Math.abs(exact - sent) < 0.75 ? sent : (int) Math.round(exact);
    }
    /** The load a step stands for. */
    public static double load(int step) { return step / (double) STEPS; }
}
