package dev.siliconics.core.quantum;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

/** Picks from kinds of ore by weight. One of them can be favoured, which makes it more common but never certain. */
public final class OreMix<T> {
    private final Map<T, Double> weights = new LinkedHashMap<>();
    private double total;
    private T favoured;
    private double factor = 1;

    /** Kinds that share this weight. A kind may be added more than once. */
    public void add(List<T> kinds, int weight) {
        for (T kind : kinds) weights.merge(kind, (double) weight / kinds.size(), Double::sum);
        if (!kinds.isEmpty()) total += weight;
    }
    public boolean has(T kind) { return weights.containsKey(kind); }
    /** Multiplies the weight of one kind. This takes the place of an earlier favour. */
    public void favour(T kind, double factor) {
        favoured = kind;
        this.factor = factor;
    }

    private double weight(T kind) { return weights.getOrDefault(kind, 0.0) * (kind.equals(favoured) ? factor : 1); }
    private double sum() { return total + weights.getOrDefault(favoured, 0.0) * (factor - 1); }

    /** The share of all picks that this kind gets, from 0 to 1. */
    public double share(T kind) { return sum() <= 0 ? 0 : weight(kind) / sum(); }

    /** One kind for a number from 0 to 1, or null if there are none. */
    public T pick(DoubleSupplier random) {
        double at = random.getAsDouble() * sum();
        T last = null;
        for (T kind : weights.keySet()) {
            last = kind;
            if ((at -= weight(kind)) < 0) return kind;
        }
        return last;
    }
}
