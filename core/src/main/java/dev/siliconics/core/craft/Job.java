package dev.siliconics.core.craft;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.sim.SimSettings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A plan being carried out. The job owns every item it holds until a step uses it or the network takes it back.
 * Not thread safe: drive it from the thread that owns the network.
 */
public final class Job {
    /** Processor operations for one craft step, or for one GPU batch of equal steps. */
    public static final int STEP_OPERATIONS = 20;

    /** What a job needs from its network. */
    public interface Host {
        /** Puts items into storage and returns how many were taken, which is fewer when storage is full. */
        long store(ResKey key, long amount);

        /** Sends one run of a machine recipe to a machine of its group. False if none can take it now. */
        boolean send(Recipe recipe);

        /** Sends up to {@code runs} runs at once, which machines that work in parallel take in one go. Returns how many went. */
        default long send(Recipe recipe, long runs) {
            long sent = 0;
            while (sent < runs && send(recipe)) sent++;
            return sent;
        }

        /** Takes up to {@code max} of the items that machines have handed back and returns how many. */
        long collect(ResKey key, long max);

        /** Whether fabricated recipes can be made at all. */
        boolean hasFabricator();
    }

    public enum Reason { CRAFTING, BATCHING, WAITING_FOR_MACHINE, STORAGE_FULL, SLOW_CPU, SLOW_RAM, NO_FABRICATOR }

    /** Which part the network is short of, if any. */
    public enum Shortage { NONE, CPU, RAM }

    /** {@code machine} names the machine group waited for, and is empty for every other reason. */
    public record Status(Reason reason, String machine) { }

    /** Everything needed to carry on after a reload. {@code left} holds each step with the runs it still has. */
    public record Saved(ResAmount want, List<Step> left, long totalRuns, Map<ResKey, Long> held,
            Map<ResKey, Long> due, double operations, boolean cancelled) { }

    private static final class Work {
        final Recipe recipe;
        /** Amounts one run takes and gives back, with repeated keys added together. */
        final Map<ResKey, Long> in = new LinkedHashMap<>();
        final Map<ResKey, Long> out = new LinkedHashMap<>();
        long left;

        Work(Step step) {
            recipe = step.recipe();
            left = step.times();
            for (Ingredient i : recipe.inputs()) in.merge(i.options().getFirst(), i.count(), Long::sum);
            out.merge(recipe.result().key(), recipe.result().amount(), Long::sum);
            for (ResAmount extra : recipe.extras()) out.merge(extra.key(), extra.amount(), Long::sum);
        }
    }

    private final ResAmount want;
    private final long totalRuns;
    private final List<Work> work = new ArrayList<>();
    private final Map<ResKey, Long> held = new LinkedHashMap<>();
    private final Map<ResKey, Long> due = new LinkedHashMap<>();
    /** Result per run of each machine recipe, to turn items still due back into runs still out. */
    private final Map<ResKey, Long> machineYield = new HashMap<>();
    private double operations;
    private boolean cancelled;

    private int cursor;
    private Reason reason = Reason.CRAFTING;
    private String machine = "";

    /**
     * {@code reserved} must already be out of the network and cover everything the plan uses. Anything beyond that
     * is handed back.
     */
    public Job(Plan plan, Map<ResKey, Long> reserved) {
        if (!plan.canStart()) throw new IllegalArgumentException("Plan for " + plan.want() + " is not complete");
        plan.used().forEach((key, n) -> {
            if (reserved.getOrDefault(key, 0L) < n) throw new IllegalArgumentException("Too little " + key + " reserved");
        });
        this.want = plan.want();
        this.totalRuns = plan.stepCount();
        reserved.forEach((key, n) -> add(held, key, n));
        plan.steps().forEach(this::addStep);
    }

    private Job(Saved saved) {
        this.want = saved.want();
        this.totalRuns = saved.totalRuns();
        this.operations = saved.operations();
        this.cancelled = saved.cancelled();
        saved.held().forEach((key, n) -> add(held, key, n));
        saved.due().forEach((key, n) -> add(due, key, n));
        saved.left().forEach(this::addStep);
    }

    public static Job load(Saved saved) { return new Job(saved); }

    public Saved save() {
        List<Step> left = work.stream().map(w -> new Step(w.recipe, w.left)).toList();
        return new Saved(want, left, totalRuns, Map.copyOf(held), Map.copyOf(due), operations, cancelled);
    }

    private void addStep(Step step) {
        Work w = new Work(step);
        work.add(w);
        if (!w.recipe.fabricated()) machineYield.put(w.recipe.result().key(), w.recipe.result().amount());
    }

    private static void add(Map<ResKey, Long> map, ResKey key, long delta) {
        long total = map.getOrDefault(key, 0L) + delta;
        if (total == 0) map.remove(key);
        else map.put(key, total);
    }

    public ResAmount want() { return want; }

    public boolean isCancelled() { return cancelled; }

    /** Items the job is keeping. */
    public Map<ResKey, Long> held() { return Collections.unmodifiableMap(held); }

    /** Items machines still have to hand back. */
    public Map<ResKey, Long> due() { return Collections.unmodifiableMap(due); }

    /** True once nothing is left to run, to wait for or to hand back. */
    public boolean isDone() {
        return held.isEmpty() && due.isEmpty() && work.stream().allMatch(w -> w.left == 0);
    }

    /** RAM the job still needs: a fixed part, plus some for each different recipe left to run. */
    public double ramMb(SimSettings settings) {
        long recipes = work.stream().filter(w -> w.left > 0).map(w -> w.recipe.id()).distinct().count();
        return settings.mbPerPlan() + recipes * settings.mbPerPlanStep();
    }

    /** From 0 to 1, by recipe runs finished. A run out at a machine does not count until its result is back. */
    public double progress() {
        if (totalRuns == 0) return 1;
        double open = 0;
        for (Work w : work) open += w.left;
        for (Map.Entry<ResKey, Long> e : due.entrySet()) {
            Long perRun = machineYield.get(e.getKey());
            if (perRun != null) open += (double) e.getValue() / perRun;
        }
        return Math.max(0, Math.min(1, 1 - open / totalRuns));
    }

    /** Why the job is going as it is, as of the last {@link #advance}. */
    public Status status(Shortage shortage) {
        Reason shown = reason;
        if ((reason == Reason.CRAFTING || reason == Reason.BATCHING) && shortage != Shortage.NONE) {
            shown = shortage == Shortage.CPU ? Reason.SLOW_CPU : Reason.SLOW_RAM;
        }
        return new Status(shown, shown == Reason.WAITING_FOR_MACHINE ? machine : "");
    }

    /**
     * Stops the job and hands back what it holds. Results still out at machines are passed on as they return. Cancelling
     * again gives up on those results, for a machine that was removed and will never hand them back.
     */
    public void cancel(Host host) {
        if (cancelled) due.clear();
        cancelled = true;
        work.forEach(w -> w.left = 0);
        collect(host);
        flush(host);
    }

    /**
     * Carries the job on with this much processor time. Up to {@code gpuWidth} equal steps cost the same as one.
     * Returns the operations it could not use; up to one step's worth is kept for next time.
     */
    public double advance(double operations, int gpuWidth, Host host) {
        this.operations += operations;
        collect(host);
        Tick tick = new Tick(host, Math.max(1, gpuWidth), host.hasFabricator());
        boolean saving = false;
        for (int ready; (ready = countReady(tick)) > 0;) {
            if (this.operations < STEP_OPERATIONS) {
                saving = true;
                break;
            }
            long quota = Math.max(1, (long) (this.operations / STEP_OPERATIONS) / ready);
            // Each pass starts after the last step served, so a slow processor still gets round to all of them.
            int from = cursor;
            runSteps(tick, from, work.size(), quota);
            runSteps(tick, 0, from, quota);
        }
        boolean storageFull = flush(host);
        if (tick.crafted) {
            reason = tick.batched ? Reason.BATCHING : Reason.CRAFTING;
        } else if (saving) {
            if (reason != Reason.BATCHING) reason = Reason.CRAFTING;
        } else if (tick.refused != null) {
            waitFor(tick.refused);
        } else if (tick.noFabricator) {
            reason = Reason.NO_FABRICATOR;
        } else if (storageFull) {
            reason = Reason.STORAGE_FULL;
        } else if (!due.isEmpty()) {
            waitFor(machineOwing());
        }
        // Operations cannot be hoarded while nothing can run, or a machine coming free would cause a burst.
        double spare = Math.max(0, this.operations - STEP_OPERATIONS);
        this.operations -= spare;
        return spare;
    }

    /** What has happened so far in one call to {@link #advance}. */
    private static final class Tick {
        final Host host;
        final long width;
        final boolean fabricator;
        final Set<Work> blocked = new HashSet<>();
        boolean crafted;
        boolean batched;
        boolean noFabricator;
        String refused;

        Tick(Host host, long width, boolean fabricator) {
            this.host = host;
            this.width = width;
            this.fabricator = fabricator;
        }

        boolean canRun(Work w) {
            if (blocked.contains(w)) return false;
            if (w.recipe.fabricated() && !fabricator) {
                noFabricator = true;
                return false;
            }
            return true;
        }
    }

    private interface Visitor {
        /** May start up to {@code runs} of the step, and returns how many it sent to machines. */
        long visit(int index, Work w, long runs);
    }

    /**
     * Walks the unfinished steps in plan order, offering each the runs it can start with what is held and not
     * needed by an earlier step. The figures follow what the visitor does, so no item is offered twice.
     */
    private void walk(Visitor visitor) {
        Map<ResKey, Long> balance = new HashMap<>(due);
        Map<ResKey, Long> need = new HashMap<>();
        for (int i = 0; i < work.size(); i++) {
            Work w = work.get(i);
            if (w.left == 0) continue;
            long runs = w.left;
            for (Map.Entry<ResKey, Long> in : w.in.entrySet()) {
                long free = held.getOrDefault(in.getKey(), 0L) - need.getOrDefault(in.getKey(), 0L);
                runs = Math.min(runs, Math.max(0, free) / in.getValue());
            }
            if (runs > 0) {
                long sent = visitor.visit(i, w, runs);
                if (sent > 0) w.out.forEach((key, made) -> balance.merge(key, made * sent, Long::sum));
            }
            reserve(w, balance, need);
        }
    }

    private int countReady(Tick tick) {
        int[] count = new int[1];
        walk((i, w, runs) -> {
            if (tick.canRun(w)) count[0]++;
            return 0;
        });
        return count[0];
    }

    /** Gives each ready step from {@code from} up to {@code to} at most {@code quota} batches. */
    private void runSteps(Tick tick, int from, int to, long quota) {
        walk((i, w, ready) -> {
            if (i < from || i >= to || operations < STEP_OPERATIONS || !tick.canRun(w)) return 0;
            long batches = Math.min(quota, (long) (operations / STEP_OPERATIONS));
            long runs = batches > ready / tick.width ? ready : batches * tick.width;
            boolean fabricated = w.recipe.fabricated();
            long done = fabricated ? craft(w, runs) : send(w, runs, tick.host);
            if (done < runs) {
                tick.blocked.add(w);
                tick.refused = w.recipe.maker();
            }
            if (done == 0) return 0;
            operations -= (double) STEP_OPERATIONS * ((done - 1) / tick.width + 1);
            cursor = i + 1;
            tick.crafted = true;
            tick.batched |= tick.width > 1 && done > 1;
            return fabricated ? 0 : done;
        });
    }

    private void waitFor(String maker) {
        reason = Reason.WAITING_FOR_MACHINE;
        machine = maker;
    }

    private String machineOwing() {
        for (Work w : work) {
            if (!w.recipe.fabricated() && w.out.keySet().stream().anyMatch(due::containsKey)) return w.recipe.maker();
        }
        return "";
    }

    /**
     * Notes what the rest of a step's runs take from what is held now. Walking the steps in order with this shows
     * how much of each item earlier steps depend on, which is what keeps a later step from starving them.
     */
    private static void reserve(Work w, Map<ResKey, Long> balance, Map<ResKey, Long> need) {
        w.in.forEach((key, take) -> {
            long back = w.out.getOrDefault(key, 0L);
            long lowest = balance.getOrDefault(key, 0L) - take - (w.left - 1) * Math.max(0, take - back);
            need.merge(key, Math.max(0, -lowest), Math::max);
            balance.merge(key, -take * w.left, Long::sum);
        });
        w.out.forEach((key, made) -> balance.merge(key, made * w.left, Long::sum));
    }

    private long craft(Work w, long runs) {
        w.in.forEach((key, n) -> add(held, key, -n * runs));
        w.out.forEach((key, n) -> add(held, key, n * runs));
        w.left -= runs;
        return runs;
    }

    private long send(Work w, long runs, Host host) {
        long sent = host.send(w.recipe, runs);
        if (sent <= 0) return 0;
        w.in.forEach((key, n) -> add(held, key, -n * sent));
        w.out.forEach((key, n) -> add(due, key, n * sent));
        w.left -= sent;
        return sent;
    }

    private void collect(Host host) {
        for (ResKey key : List.copyOf(due.keySet())) {
            long got = host.collect(key, due.get(key));
            add(due, key, -got);
            add(held, key, got);
        }
    }

    /** Stores everything no remaining step depends on. True if storage would not take it all. */
    private boolean flush(Host host) {
        if (held.isEmpty()) return false;
        Map<ResKey, Long> balance = new HashMap<>(due);
        Map<ResKey, Long> need = new HashMap<>();
        for (Work w : work) {
            if (w.left > 0) reserve(w, balance, need);
        }
        boolean full = false;
        for (ResKey key : List.copyOf(held.keySet())) {
            long free = held.get(key) - need.getOrDefault(key, 0L);
            if (free <= 0) continue;
            long stored = host.store(key, free);
            add(held, key, -stored);
            full |= stored < free;
        }
        return full;
    }
}
