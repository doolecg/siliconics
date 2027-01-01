package dev.siliconics.core.craft;

import dev.siliconics.core.Seq;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.ToDoubleFunction;

/**
 * Plans in one pass over the recipe tree, item by item, adding up what every recipe above an item needs of it before
 * working out its own runs. Its work grows with the recipes and not with the paths through them, which is what a
 * GregTech tree needs. By-products are not counted on, as the step that makes one may come after the step that wants it.
 * It chooses one recipe and one option for each item and never goes back on that, so
 * {@link Search} stays first for small trees, loops and stores that run short.
 *
 * <p>An ingredient that the recipe gives back at least in full, such as a programmed circuit or a mould, is a tool: it
 * is needed once, not once for every run.
 */
final class Totals {
    private final ResAmount want;
    private final Stock stock;
    private final RecipeBook book;
    private final ToDoubleFunction<Recipe> cost;

    private final Map<ResKey, Recipe> chosen = new HashMap<>();
    private final Set<ResKey> obtainable = new HashSet<>();
    private final Map<ResKey, Long> stored = new HashMap<>();

    private Totals(ResAmount want, Stock stock, RecipeBook book, ToDoubleFunction<Recipe> cost) {
        this.want = want; this.stock = stock; this.book = book; this.cost = cost;
    }

    /** A plan, or null where the chosen recipes go round in a loop, which only the search can handle. */
    static Plan plan(ResAmount want, Stock stock, RecipeBook book, ToDoubleFunction<Recipe> cost) {
        return new Totals(want, stock, book, cost).run();
    }

    /** True where every run gives back at least all it takes of this ingredient, counting each place it is named. */
    static boolean isTool(Recipe r, Ingredient in) {
        if (in.options().size() != 1) return false;
        ResKey key = in.options().get(0);
        long back = r.result().key().equals(key) ? r.result().amount() : 0;
        for (ResAmount extra : r.extras()) if (extra.key().equals(key)) back += extra.amount();
        return back >= held(r, key);
    }

    /** What one run holds at once of a key, or too much to count where the key is only one of several options. */
    private static long held(Recipe r, ResKey key) {
        long n = 0;
        for (Ingredient in : r.inputs()) {
            if (!in.options().contains(key)) continue;
            if (in.options().size() != 1) return Long.MAX_VALUE;
            n += in.count();
        }
        return n;
    }

    private long stored(ResKey key) { return stored.computeIfAbsent(key, k -> Math.max(0, stock.count(k))); }

    private Plan run() {
        List<ResKey> order = order();
        if (order == null) return null;
        Map<ResKey, Long> demand = new HashMap<>(), tools = new HashMap<>();
        Map<ResKey, Long> used = new LinkedHashMap<>(), missing = new LinkedHashMap<>();
        Map<ResKey, Long> runs = new HashMap<>();
        demand.put(want.key(), want.amount());
        for (ResKey key : order) {
            checkInterrupted();
            long need = Math.addExact(demand.getOrDefault(key, 0L), tools.getOrDefault(key, 0L));
            if (need <= 0) continue;
            if (!key.equals(want.key())) {
                long fromStore = Math.min(need, stored(key));
                if (fromStore > 0) used.merge(key, fromStore, Long::sum);
                need -= fromStore;
            }
            if (need <= 0) continue;
            Recipe r = chosen.get(key);
            if (r == null) {
                missing.merge(key, need, Long::sum);
                continue;
            }
            long times = (need - 1) / r.result().amount() + 1;
            runs.put(key, times);
            for (Ingredient in : r.inputs()) {
                ResKey part = pick(in);
                if (isTool(r, in)) tools.merge(part, held(r, part), Math::max);
                else demand.merge(part, Math.multiplyExact(times, in.count()), Math::addExact);
            }
        }
        List<Step> steps = new ArrayList<>();
        Map<ResKey, Long> crafted = new LinkedHashMap<>();
        long total = 0;
        for (int i = order.size() - 1; i >= 0; i--) {
            ResKey key = order.get(i);
            Long times = runs.get(key);
            if (times == null) continue;
            Recipe r = chosen.get(key);
            List<Ingredient> inputs = r.inputs().stream().map(in -> new Ingredient(List.of(pick(in)), in.count())).toList();
            steps.add(new Step(new Recipe(r.id(), r.result(), inputs, r.extras(), r.maker(), r.fabricated(), r.setting()), times));
            crafted.merge(key, Math.multiplyExact(times, r.result().amount()), Long::sum);
            total = Math.addExact(total, times);
        }
        long recipes = steps.stream().map(s -> s.recipe().id()).distinct().count();
        return new Plan(want, used, List.copyOf(steps), missing, crafted, total, 64 + recipes, false);
    }

    /**
     * Chooses a recipe for each item that can be had, then puts the items in an order where everything that needs an
     * item comes before it. Null if the choices make a loop.
     */
    private List<ResKey> order() {
        reachable();
        List<ResKey> post = new ArrayList<>();
        Map<ResKey, Boolean> state = new HashMap<>();
        // Depth first without the call stack, as GregTech trees are deeper than a background thread's stack allows.
        ArrayDeque<Object[]> todo = new ArrayDeque<>();
        todo.push(new Object[] {want.key(), 0});
        state.put(want.key(), false);
        while (!todo.isEmpty()) {
            checkInterrupted();
            Object[] top = todo.peek();
            ResKey key = (ResKey) top[0];
            Recipe r = choose(key);
            int next = (int) top[1];
            if (r == null || next >= r.inputs().size()) {
                todo.pop();
                state.put(key, true);
                post.add(key);
                continue;
            }
            top[1] = next + 1;
            ResKey part = pick(r.inputs().get(next));
            Boolean seen = state.get(part);
            if (seen == null) {
                state.put(part, false);
                todo.push(new Object[] {part, 0});
            } else if (!seen) {
                return null;
            }
        }
        return Seq.reversed(post);
    }

    private Recipe choose(ResKey key) {
        if (chosen.containsKey(key)) return chosen.get(key);
        List<Recipe> options = new ArrayList<>(book.making(key));
        if (cost != null) options.sort((a, b) -> Double.compare(cost.applyAsDouble(a) / a.result().amount(), cost.applyAsDouble(b) / b.result().amount()));
        Recipe pick = null;
        for (Recipe r : options) {
            if (r.inputs().stream().allMatch(in -> in.options().stream().anyMatch(obtainable::contains))) {
                pick = r;
                break;
            }
        }
        // With nothing that can run, the first one at least says what to get.
        if (pick == null && !options.isEmpty()) pick = options.get(0);
        chosen.put(key, pick);
        return pick;
    }

    /** The first option that can be had, with any in store before those that have to be made. */
    private ResKey pick(Ingredient in) {
        for (ResKey option : in.options()) if (stored(option) > 0) return option;
        for (ResKey option : in.options()) if (obtainable.contains(option)) return option;
        return in.options().get(0);
    }

    /** Everything that is in store or can be made from what is, starting from the wanted item and working down. */
    private void reachable() {
        Map<ResKey, List<Recipe>> usedBy = new HashMap<>();
        Set<ResKey> seen = new HashSet<>(List.of(want.key()));
        ArrayDeque<ResKey> queue = new ArrayDeque<>(List.of(want.key()));
        ArrayDeque<ResKey> fresh = new ArrayDeque<>();
        while (!queue.isEmpty()) {
            checkInterrupted();
            ResKey key = queue.remove();
            if (stored(key) > 0 && obtainable.add(key)) fresh.add(key);
            for (Recipe r : book.making(key)) {
                if (r.inputs().isEmpty() && obtainable.add(key)) fresh.add(key);
                for (Ingredient in : r.inputs()) {
                    for (ResKey option : in.options()) {
                        usedBy.computeIfAbsent(option, k -> new ArrayList<>()).add(r);
                        if (seen.add(option)) queue.add(option);
                    }
                }
            }
        }
        while (!fresh.isEmpty()) {
            for (Recipe r : usedBy.getOrDefault(fresh.remove(), List.of())) {
                if (r.inputs().stream().allMatch(in -> in.options().stream().anyMatch(obtainable::contains)) && obtainable.add(r.result().key())) fresh.add(r.result().key());
            }
        }
    }

    private static void checkInterrupted() {
        if (Thread.interrupted()) throw new CancellationException("Planning was interrupted");
    }
}
