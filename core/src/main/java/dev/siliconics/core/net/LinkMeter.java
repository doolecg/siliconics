package dev.siliconics.core.net;

import java.util.*;

/** Per-link item budgets for the simulation thread. Tick values must be nondecreasing. */
public final class LinkMeter {
    private record Key(boolean bridge, int id) {
        Key(Hop.Link link) { this(link.bridge(), link.id()); }
    }

    private static final class Budget {
        double rate;
        double credit;
        long tick;
        final long first;
        final long[] usedTick;
        final double[] used;
        /** Asks for this link in the tick {@code askTick}, and in the last tick before it that had any. */
        long askTick;
        int asks, asksBefore;
        /** Items moved in each of the last {@link #HISTORY} steps of {@link #STEP} ticks, and which step each slot holds. */
        final double[] moved = new double[HISTORY];
        final long[] movedStep = new long[HISTORY];

        Budget(double rate, long tick, int window) {
            this.rate = rate;
            this.tick = tick;
            first = tick;
            credit = rate;
            usedTick = new long[window];
            used = new double[window];
            Arrays.fill(movedStep, -1);
        }

        void advance(double rate, long now) {
            if (now < tick) throw new IllegalArgumentException("Tick moved backwards");
            credit = Math.min(rate * used.length, credit + (now - tick) * this.rate);
            tick = now;
            this.rate = rate;
            if (askTick != now) {
                if (asks > 0) asksBefore = asks;
                asks = 0;
                askTick = now;
            }
        }

        /** What one more ask in this tick may have: an even share among those who asked last time and have not yet. */
        double share() { return credit / Math.max(1, asksBefore - asks); }

        void spend(double amount) {
            credit = Math.max(0, credit - amount);
            int slot = Math.floorMod(tick, used.length);
            if (usedTick[slot] != tick) {
                usedTick[slot] = tick;
                used[slot] = 0;
            }
            used[slot] += amount;
            long step = Math.floorDiv(tick, STEP);
            int at = (int) Math.floorMod(step, HISTORY);
            if (movedStep[at] != step) {
                movedStep[at] = step;
                moved[at] = 0;
            }
            moved[at] += amount;
        }

        /** The share of its speed the link used in each finished step, oldest first. */
        List<Double> history(long now) {
            long last = Math.floorDiv(now, STEP) - 1;
            double capacity = rate * STEP;
            var out = new ArrayList<Double>(HISTORY);
            for (long step = last - HISTORY + 1; step <= last; step++) {
                // Steps from before the link existed count as idle rather than missing, so every graph is the same width.
                int at = (int) Math.floorMod(step, HISTORY);
                double items = step >= 0 && movedStep[at] == step ? moved[at] : 0;
                out.add(capacity <= 0 ? 0 : Math.min(1, items / capacity));
            }
            return out;
        }

        double load(long now) {
            double total = 0;
            for (int i = 0; i < used.length; i++) {
                long age = now - usedTick[i];
                if (age >= 0 && age < used.length) total += used[i];
            }
            double capacity = rate * Math.min(used.length, now - first + 1);
            return capacity <= 0 ? 0 : Math.min(1, total / capacity);
        }
    }

    /** Ticks in one step of a link's history, and how many steps it keeps: one minute. */
    public static final int STEP = 40, HISTORY = 30;

    private final Map<Key, Budget> budgets = new HashMap<>();
    private double itemsPerGb;
    private final int window;
    /** The credit of each link charged since a trial began, or null outside one. */
    private Map<Key, Double> trial;

    public LinkMeter() { this(16, 40); }

    /** Sets items per Gb per tick and the maximum credit and load window in ticks. */
    public LinkMeter(double itemsPerGb, int window) {
        if (!(itemsPerGb > 0) || !Double.isFinite(itemsPerGb) || window < 1) {
            throw new IllegalArgumentException("Invalid link budget");
        }
        this.itemsPerGb = itemsPerGb;
        this.window = window;
    }

    public void itemsPerGb(double next, long tick) {
        if (!(next > 0) || !Double.isFinite(next)) throw new IllegalArgumentException("Invalid link budget");
        if (next == itemsPerGb) return;
        // Keep the history and settle elapsed credit at the rate that was active before the reload.
        for (Budget budget : budgets.values()) budget.advance(budget.rate / itemsPerGb * next, tick);
        itemsPerGb = next;
    }

    /**
     * Returns how many items can move now. Call use with the amount actually moved. A busy link is shared evenly among
     * those that asked for it in its last busy tick, so whoever asks first cannot keep the others waiting for ever.
     */
    public long allow(Path path, long want, long tick) {
        if (want <= 0 || path.hops().isEmpty()) return Math.max(0, want);
        var available = available(path, tick);
        available.replaceAll((key, credit) -> budgets.get(key).share());
        // A dry run asks again for what it will really move, so only real asks count towards the share.
        if (trial == null) available.keySet().forEach(key -> budgets.get(key).asks++);
        long high = want;
        for (var hop : path.hops()) high = Math.min(high, (long) total(hop, available));
        if (allocate(path, high, available) != null) return high;
        long low = 0;
        while (low < high) {
            long middle = low + (high - low) / 2 + 1;
            if (allocate(path, middle, available) == null) high = middle - 1;
            else low = middle;
        }
        return low;
    }

    /** Charges the items that actually moved at the supplied simulation tick. */
    public void use(Path path, long amount, long tick) {
        if (amount < 0) throw new IllegalArgumentException("Negative item count");
        if (amount == 0 || path.hops().isEmpty()) return;
        var available = available(path, tick);
        var used = allocate(path, amount, available);
        if (used == null) throw new IllegalArgumentException("Item count exceeds available link budget");
        used.forEach((key, credit) -> {
            var budget = budgets.get(key);
            if (trial == null) budget.spend(credit);
            else {
                trial.putIfAbsent(key, budget.credit);
                budget.credit = Math.max(0, budget.credit - credit);
            }
        });
    }

    /**
     * Until {@link #endTrial}, charges only count against later ones. A dry run over several stores behind one link needs
     * this, or each of them is offered all that the link can carry.
     */
    public void beginTrial() {
        if (trial != null) throw new IllegalStateException("A trial is running");
        trial = new HashMap<>();
    }

    public boolean trying() { return trial != null; }

    /** Gives back what was charged since the trial began. */
    public void endTrial() {
        trial.forEach((key, credit) -> budgets.get(key).credit = credit);
        trial = null;
    }

    private Map<Key, Double> available(Path path, long tick) {
        var available = new HashMap<Key, Double>();
        for (var hop : path.hops()) {
            for (var link : hop.links()) {
                var key = new Key(link);
                if (available.containsKey(key)) continue;
                double rate = link.gb() * itemsPerGb;
                var budget = budgets.get(key);
                if (budget == null) {
                    budget = new Budget(rate, tick, window);
                    budgets.put(key, budget);
                }
                budget.advance(rate, tick);
                available.put(key, budget.credit);
            }
        }
        return available;
    }

    private static double total(Hop hop, Map<Key, Double> credit) {
        double total = 0;
        for (var link : hop.links()) total += credit.get(new Key(link));
        return total;
    }

    private static Map<Key, Double> allocate(Path path, long amount, Map<Key, Double> available) {
        var spent = new HashMap<Key, Double>();
        if (amount == 0) return spent;
        var remaining = new HashMap<>(available);
        for (var hop : path.hops()) {
            double total = total(hop, remaining);
            if (total < amount) return null;
            for (var link : hop.links()) {
                var key = new Key(link);
                double credit = remaining.get(key);
                double share = amount * (credit / total);
                remaining.put(key, credit - share);
                spent.merge(key, share, Double::sum);
            }
        }
        return spent;
    }

    /** Returns recent utilisation as a fraction from zero to one. */
    public double load(int runId, long tick) { return load(new Key(false, runId), tick); }

    public double bridgeLoad(int bridgeId, long tick) { return load(new Key(true, bridgeId), tick); }

    /** The share of its speed a link used in each of the last {@link #HISTORY} steps, oldest first. */
    public List<Double> history(int runId, long tick) { return history(new Key(false, runId), tick); }

    public List<Double> bridgeHistory(int bridgeId, long tick) { return history(new Key(true, bridgeId), tick); }

    private List<Double> history(Key key, long tick) {
        var budget = budgets.get(key);
        return budget == null ? Collections.nCopies(HISTORY, 0.0) : budget.history(tick);
    }

    private double load(Key key, long tick) {
        var budget = budgets.get(key);
        return budget == null ? 0 : budget.load(tick);
    }
}
