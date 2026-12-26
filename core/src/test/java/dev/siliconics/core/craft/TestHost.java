package dev.siliconics.core.craft;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A network with storage and machines that hand results back one tick later. */
class TestHost implements Job.Host {
    final Map<ResKey, Long> stored = new HashMap<>();
    final Map<ResKey, Long> ready = new HashMap<>();
    private final List<Recipe> working = new ArrayList<>();
    final List<String> sent = new ArrayList<>();
    /** Crafts at once unless a test puts in workers that take time. */
    final List<Worker> workers = new ArrayList<>(List.of(new Bench(1, 0)));
    boolean full;
    String busy;
    int slots = Integer.MAX_VALUE;

    @Override public long store(ResKey key, long amount) {
        if (full) return 0;
        stored.merge(key, amount, Long::sum);
        return amount;
    }

    @Override public boolean send(Recipe recipe) {
        if (recipe.maker().equals(busy) || working.size() >= slots) return false;
        working.add(recipe);
        sent.add(recipe.maker());
        return true;
    }

    @Override public long collect(ResKey key, long max) {
        long n = Math.min(max, ready.getOrDefault(key, 0L));
        if (n > 0) ready.merge(key, -n, Long::sum);
        return n;
    }

    @Override public List<Worker> workers() { return workers; }

    /** A worker that takes this many ticks for a batch. */
    record Bench(long id, int ticks) implements Worker { }

    /** One tick of a job that has the network to itself. Returns the operations left over. */
    double advance(Job job, double operations, int width) {
        Crew crew = new Crew(workers);
        job.work(crew);
        return job.advance(operations, width, this, crew);
    }

    void tickMachines() {
        for (Recipe r : working) {
            ready.merge(r.result().key(), r.result().amount(), Long::sum);
            for (ResAmount extra : r.extras()) ready.merge(extra.key(), extra.amount(), Long::sum);
        }
        working.clear();
    }

    /** What must end up in storage when every step of a plan has run on its reserved ingredients. */
    static Map<ResKey, Long> expected(Plan plan) {
        Map<ResKey, Long> total = new HashMap<>(plan.used());
        for (Step step : plan.steps()) {
            Recipe r = step.recipe();
            total.merge(r.result().key(), r.result().amount() * step.times(), Long::sum);
            for (ResAmount extra : r.extras()) total.merge(extra.key(), extra.amount() * step.times(), Long::sum);
            for (Ingredient in : r.inputs()) total.merge(in.options().getFirst(), -in.count() * step.times(), Long::sum);
        }
        return clean(total);
    }

    static Map<ResKey, Long> clean(Map<ResKey, Long> map) {
        Map<ResKey, Long> out = new HashMap<>(map);
        out.values().removeIf(v -> v == 0);
        return out;
    }
}
