package dev.siliconics.core.craft;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.ToDoubleFunction;

/**
 * One planning run: a backtracking search that works down from the wanted item. Strict attempts either find
 * everything or are undone. Lenient ones, used only once nothing strict works, note what is missing and carry on.
 */
final class Search {
    private static final long WORK_LIMIT = 1_000_000;
    // Each level of recipe costs a few stack frames, and background threads have small stacks.
    private static final int DEPTH_LIMIT = 400;

    private static final class GiveUp extends RuntimeException {
        private static final long serialVersionUID = 1;

        GiveUp() { super(null, null, false, false); }
    }

    private record Undo(Map<ResKey, Long> map, ResKey key, Long old) { }

    /** {@code position} in the fetch order of the ingredient that ran short, and the runs what it got would cover. */
    private record Shortage(int position, long covers) { }

    private final ResAmount want;
    private final Stock stock;
    private final RecipeBook book;
    private final ToDoubleFunction<Recipe> cost;

    private final Map<ResKey, List<Recipe>> recipes = new HashMap<>();
    private final Map<ResKey, List<Recipe>> usedBy = new HashMap<>();
    /** Keys that could ever be had. Anything else is not worth searching for. */
    private final Set<ResKey> obtainable = new HashSet<>();
    private final Map<ResKey, Double> unitCost = new HashMap<>();
    private final Map<ResKey, Long> stored = new HashMap<>();

    private final Map<ResKey, Long> used = new LinkedHashMap<>();
    private final Map<ResKey, Long> surplus = new HashMap<>();
    private final Map<ResKey, Long> missing = new LinkedHashMap<>();
    private final List<Step> raw = new ArrayList<>();
    private final List<Undo> journal = new ArrayList<>();
    private final Set<ResKey> stack = new HashSet<>();
    /** For each recipe, the order to fetch ingredients in, with the one that last ran short first. */
    private final Map<Recipe, int[]> fetchOrder = new IdentityHashMap<>();
    private long work;

    Search(ResAmount want, Stock stock, RecipeBook book, ToDoubleFunction<Recipe> cost) {
        this.want = want;
        this.stock = stock;
        this.book = book;
        this.cost = cost;
    }

    Plan run() {
        try {
            survey();
            if (cost != null) priceKeys();
            long rest = want.amount() - produce(want.key(), 0, want.amount(), true);
            if (rest > 0) add(missing, want.key(), rest);
            return finish();
        } catch (GiveUp e) {
            return new Plan(want, Map.of(), List.of(), Map.of(), Map.of(), 0, 64, true);
        }
    }

    private Plan finish() {
        List<Step> steps = group();
        Map<ResKey, Long> crafted = new LinkedHashMap<>();
        Set<String> ids = new HashSet<>();
        long runs = 0;
        for (Step step : steps) {
            Recipe r = step.recipe();
            crafted.merge(r.result().key(), times(step.times(), r.result().amount()), Long::sum);
            ids.add(r.id());
            runs += step.times();
        }
        used.values().removeIf(v -> v == 0);
        missing.values().removeIf(v -> v == 0);
        return new Plan(want, used, List.copyOf(steps), missing, crafted, runs, 64 + ids.size(), false);
    }

    /** Joins runs of the same recipe where doing the later ones early takes nothing that has not been made yet. */
    private List<Step> group() {
        List<Step> out = new ArrayList<>();
        Map<Recipe, Integer> at = new HashMap<>();
        Map<ResKey, Integer> lastMade = new HashMap<>();
        for (Step step : raw) {
            Recipe r = step.recipe();
            Integer index = at.get(r);
            if (index != null) {
                for (Ingredient in : r.inputs()) {
                    if (lastMade.getOrDefault(in.options().getFirst(), -1) > index) {
                        index = null;
                        break;
                    }
                }
            }
            if (index == null) {
                index = out.size();
                out.add(step);
                at.put(r, index);
            } else {
                out.set(index, new Step(r, out.get(index).times() + step.times()));
            }
            lastMade.merge(r.result().key(), index, Math::max);
            for (ResAmount extra : r.extras()) lastMade.merge(extra.key(), index, Math::max);
        }
        return out;
    }

    // What there is to work with.

    private List<Recipe> recipes(ResKey key) {
        return recipes.computeIfAbsent(key, book::making);
    }

    private long stored(ResKey key) {
        return stored.computeIfAbsent(key, k -> Math.max(0, stock.count(k)));
    }

    /** Walks every recipe that could matter and works out which keys can be had at all. */
    private void survey() {
        Set<ResKey> seen = new HashSet<>();
        ArrayDeque<ResKey> queue = new ArrayDeque<>();
        List<Recipe> free = new ArrayList<>();
        List<ResKey> inStock = new ArrayList<>();
        seen.add(want.key());
        queue.add(want.key());
        while (!queue.isEmpty()) {
            checkInterrupted();
            ResKey key = queue.remove();
            if (stored(key) > 0) inStock.add(key);
            for (Recipe r : recipes(key)) {
                if (r.inputs().isEmpty()) free.add(r);
                for (Ingredient in : r.inputs()) {
                    for (ResKey option : in.options()) {
                        usedBy.computeIfAbsent(option, k -> new ArrayList<>()).add(r);
                        if (seen.add(option)) queue.add(option);
                    }
                }
            }
        }
        inStock.forEach(this::reach);
        free.forEach(this::reachOutputs);
    }

    private void reach(ResKey key) {
        if (!obtainable.add(key)) return;
        ArrayDeque<ResKey> fresh = new ArrayDeque<>(List.of(key));
        while (!fresh.isEmpty()) {
            for (Recipe r : usedBy.getOrDefault(fresh.remove(), List.of())) {
                if (!ready(r)) continue;
                if (obtainable.add(r.result().key())) fresh.add(r.result().key());
                for (ResAmount extra : r.extras()) if (obtainable.add(extra.key())) fresh.add(extra.key());
            }
        }
    }

    private void reachOutputs(Recipe r) {
        reach(r.result().key());
        for (ResAmount extra : r.extras()) reach(extra.key());
    }

    private boolean ready(Recipe r) {
        for (Ingredient in : r.inputs()) {
            if (in.options().stream().noneMatch(obtainable::contains)) return false;
        }
        return true;
    }

    // Prices, used only when looking for the cheapest route.

    private void priceKeys() {
        Set<ResKey> keys = new HashSet<>(usedBy.keySet());
        keys.add(want.key());
        for (ResKey key : keys) {
            unitCost.put(key, stored(key) > 0 || recipes(key).isEmpty() ? 0 : Double.POSITIVE_INFINITY);
        }
        // Prices settle from the leaves upwards; the pass limit stops recipe loops from creeping for ever.
        boolean changed = true;
        for (int pass = 0; changed && pass < 100; pass++) {
            changed = false;
            for (ResKey key : keys) {
                checkInterrupted();
                for (Recipe r : recipes(key)) {
                    double each = runPrice(r) / r.result().amount();
                    if (each < unitCost.get(key)) {
                        unitCost.put(key, each);
                        changed = true;
                    }
                }
            }
        }
    }

    private double runPrice(Recipe r) {
        double price = cost.applyAsDouble(r);
        for (Ingredient in : r.inputs()) {
            price += in.count() * in.options().stream().mapToDouble(o -> unitCost.getOrDefault(o, 0.0)).min().orElse(0);
        }
        return price;
    }

    private List<Recipe> ordered(ResKey key, long amount) {
        List<Recipe> list = recipes(key);
        if (cost == null || list.size() < 2) return list;
        // Priced for this amount, so a recipe that makes far more than is wanted does not look cheap.
        return list.stream()
                .sorted(Comparator.comparingDouble(r -> runsFor(amount, r.result().amount()) * runPrice(r)))
                .toList();
    }

    private List<ResKey> ordered(List<ResKey> options) {
        if (cost == null || options.size() < 2) return options;
        return options.stream().sorted(Comparator.comparingDouble(o -> unitCost.getOrDefault(o, 0.0))).toList();
    }

    // The search.

    /**
     * Makes up to {@code extra} of {@code key} on top of the {@code given} already taken from the pool, which is
     * handed back first so that a recipe can use it as a seed. Returns how much of {@code extra} it got.
     */
    private long produce(ResKey key, long given, long extra, boolean lenient) {
        if (extra <= 0 || stack.contains(key) || recipes(key).isEmpty()) return 0;
        if (stack.size() >= DEPTH_LIMIT) throw new GiveUp();
        stack.add(key);
        add(surplus, key, given);
        long usedBefore = get(used, key);
        long goal = given + Math.min(extra, Long.MAX_VALUE - given);
        boolean first = true;
        while (true) {
            strictRuns(key, goal, usedBefore);
            long net = net(key, usedBefore);
            if (net >= goal || !lenient) break;
            Recipe r = usable(key, goal - net);
            if (r == null) break;
            long runs = runsFor(goal - net, out(r, key));
            long seed = selfInput(r, key);
            // Where a run gives something back, one run short of materials may be enough to get the rest going.
            if (first && (!r.extras().isEmpty() || seed > 0)) runs = 1;
            first = false;
            if (seed > 0) runs = Math.max(1, Math.min(runs, get(surplus, key) / seed));
            int mark = journal.size();
            int steps = raw.size();
            run(r, runs, true, order(r));
            if (net(key, usedBefore) <= net) {
                undo(mark, steps);
                break;
            }
        }
        stack.remove(key);
        long have = Math.max(given, Math.min(goal, net(key, usedBefore)));
        add(surplus, key, -have);
        return have - given;
    }

    /** What the runs since {@code usedBefore} have really gained: the pool less whatever came out of storage. */
    private long net(ResKey key, long usedBefore) {
        return get(surplus, key) - (get(used, key) - usedBefore);
    }

    private void strictRuns(ResKey key, long goal, long usedBefore) {
        boolean progressed = true;
        while (progressed && net(key, usedBefore) < goal) {
            progressed = false;
            for (Recipe r : ordered(key, goal - net(key, usedBefore))) {
                long made = out(r, key);
                long net;
                while ((net = net(key, usedBefore)) < goal && ready(r)) {
                    if (attempt(key, r, runsFor(goal - net, made)) == 0) break;
                    progressed = true;
                }
            }
        }
    }

    /** Runs {@code r} as many times as it can, up to {@code runs}, needing everything to be there. */
    private long attempt(ResKey key, Recipe r, long runs) {
        int[] order = order(r);
        boolean[] led = new boolean[order.length];
        while (runs > 0) {
            // Nothing outside the wanted item's own loop can be undone past this point, so the log can go.
            if (stack.size() == 1) journal.clear();
            int mark = journal.size();
            int steps = raw.size();
            long before = get(surplus, key) - get(used, key);
            Shortage shortage = run(r, runs, false, order);
            if (shortage == null && get(surplus, key) - get(used, key) > before) return runs;
            undo(mark, steps);
            if (shortage == null) {
                runs /= 2;
            } else if (shortage.position == 0) {
                // Nothing was fetched ahead of it, so this is as far as that ingredient goes.
                runs = Math.min(runs - 1, shortage.covers);
            } else {
                // Something fetched earlier may have taken what it needed: let it go first and see.
                int starved = order[shortage.position];
                System.arraycopy(order, 0, order, 1, shortage.position);
                order[0] = starved;
                if (!led[starved]) {
                    led[starved] = true;
                    continue;
                }
                runs /= 2;
            }
            Arrays.fill(led, false);
        }
        return 0;
    }

    /** Fetches the ingredients for {@code runs} and adds the results, or says which ingredient ran short. */
    private Shortage run(Recipe r, long runs, boolean lenient, int[] order) {
        List<List<ResAmount>> taken = new ArrayList<>(order.length);
        for (int i = 0; i < order.length; i++) taken.add(new ArrayList<>(2));
        for (int position = 0; position < order.length; position++) {
            Ingredient in = r.inputs().get(order[position]);
            long need = times(runs, in.count());
            long got = obtain(in, need, lenient, taken.get(order[position]));
            if (got < need) return new Shortage(position, got / in.count());
        }
        add(surplus, r.result().key(), times(runs, r.result().amount()));
        for (ResAmount extra : r.extras()) add(surplus, extra.key(), times(runs, extra.amount()));
        reachOutputs(r);
        record(r, runs, taken);
        return null;
    }

    /** Takes {@code need} of an ingredient: leftovers first, then storage, then crafting. */
    private long obtain(Ingredient in, long need, boolean lenient, List<ResAmount> segments) {
        checkInterrupted();
        if (++work > WORK_LIMIT) throw new GiveUp();
        List<ResKey> options = ordered(in.options());
        long[] taken = new long[options.size()];
        long rest = need;
        for (int i = 0; rest > 0 && i < taken.length; i++) {
            long n = Math.min(rest, get(surplus, options.get(i)));
            add(surplus, options.get(i), -n);
            taken[i] += n;
            rest -= n;
        }
        for (int i = 0; rest > 0 && i < taken.length; i++) {
            ResKey option = options.get(i);
            long n = Math.min(rest, stored(option) - get(used, option));
            add(used, option, n);
            taken[i] += n;
            rest -= n;
        }
        int fallback = -1;
        if (lenient && rest > 0) {
            for (int i = 0; fallback < 0 && i < taken.length; i++) {
                if (!stack.contains(options.get(i)) && usable(options.get(i), rest) != null) fallback = i;
            }
        }
        for (int i = 0; rest > 0 && i < taken.length; i++) {
            // The fallback is left to the lenient call below, which makes the strict attempt itself.
            if (i == fallback || !obtainable.contains(options.get(i))) continue;
            long n = produce(options.get(i), taken[i], rest, false);
            taken[i] += n;
            rest -= n;
        }
        if (lenient && rest > 0) {
            int i = Math.max(0, fallback);
            if (fallback >= 0) {
                long n = produce(options.get(i), taken[i], rest, true);
                taken[i] += n;
                rest -= n;
            }
            add(missing, options.get(i), rest);
            taken[i] += rest;
            rest = 0;
        }
        for (int i = 0; i < taken.length; i++) {
            if (taken[i] > 0) segments.add(new ResAmount(options.get(i), taken[i]));
        }
        return need - rest;
    }

    /** The preferred recipe for {@code key} that does not need something already being made to make it. */
    private Recipe usable(ResKey key, long amount) {
        for (Recipe r : ordered(key, amount)) {
            boolean selfFeeding = out(r, key) > selfInput(r, key);
            if (r.inputs().stream().allMatch(in -> in.options().stream()
                    .anyMatch(o -> o.equals(key) ? selfFeeding : !stack.contains(o)))) {
                return r;
            }
        }
        return null;
    }

    private static long out(Recipe r, ResKey key) {
        long n = r.result().key().equals(key) ? r.result().amount() : 0;
        for (ResAmount extra : r.extras()) if (extra.key().equals(key)) n += extra.amount();
        return n;
    }

    private static long selfInput(Recipe r, ResKey key) {
        long n = 0;
        for (Ingredient in : r.inputs()) {
            if (in.options().size() == 1 && in.options().getFirst().equals(key)) n += in.count();
        }
        return n;
    }

    private int[] order(Recipe r) {
        return fetchOrder.computeIfAbsent(r, k -> {
            int[] order = new int[k.inputs().size()];
            for (int i = 0; i < order.length; i++) order[i] = i;
            return order;
        });
    }

    /** Writes down the runs, split so that each step names exactly which option every run takes. */
    private void record(Recipe r, long runs, List<List<ResAmount>> taken) {
        int size = taken.size();
        int[] index = new int[size];
        long[] spent = new long[size];
        for (long left = runs; left > 0;) {
            long group = left;
            for (int i = 0; i < size; i++) {
                group = Math.min(group, (taken.get(i).get(index[i]).amount() - spent[i]) / r.inputs().get(i).count());
            }
            // Zero means the next run straddles two options and has to be written on its own.
            long n = Math.max(1, group);
            List<Ingredient> inputs = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                for (long need = n * r.inputs().get(i).count(); need > 0;) {
                    ResAmount head = taken.get(i).get(index[i]);
                    long part = Math.min(need, head.amount() - spent[i]);
                    inputs.add(new Ingredient(List.of(head.key()), part / n));
                    need -= part;
                    spent[i] += part;
                    if (spent[i] == head.amount()) {
                        index[i]++;
                        spent[i] = 0;
                    }
                }
            }
            raw.add(new Step(new Recipe(r.id(), r.result(), inputs, r.extras(), r.maker(), r.fabricated(), r.setting()), n));
            left -= n;
        }
    }

    // Amounts that can be undone.

    private static long get(Map<ResKey, Long> map, ResKey key) {
        return map.getOrDefault(key, 0L);
    }

    private void add(Map<ResKey, Long> map, ResKey key, long delta) {
        if (delta == 0) return;
        Long old = map.get(key);
        journal.add(new Undo(map, key, old));
        try {
            map.put(key, Math.addExact(old == null ? 0 : old, delta));
        } catch (ArithmeticException e) {
            throw new GiveUp();
        }
    }

    private void undo(int mark, int steps) {
        for (int i = journal.size() - 1; i >= mark; i--) {
            Undo undo = journal.remove(i);
            if (undo.old == null) undo.map.remove(undo.key);
            else undo.map.put(undo.key, undo.old);
        }
        raw.subList(steps, raw.size()).clear();
    }

    private static long runsFor(long amount, long perRun) {
        return (amount - 1) / perRun + 1;
    }

    private static long times(long a, long b) {
        try {
            return Math.multiplyExact(a, b);
        } catch (ArithmeticException e) {
            throw new GiveUp();
        }
    }

    private static void checkInterrupted() {
        if (Thread.interrupted()) throw new CancellationException("Planning was interrupted");
    }
}
