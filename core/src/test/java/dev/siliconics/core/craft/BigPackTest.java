package dev.siliconics.core.craft;

import static dev.siliconics.core.craft.Books.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * Packs the size of All the Mods or GregTech: deep recipe trees, many inputs, fluids, programmed circuits that a recipe
 * needs but does not use up, and amounts past what an int holds.
 */
class BigPackTest {
    private static final int LAYERS = 20, PER_LAYER = 25, RAWS = 20;

    /** A tree like GregTech's circuits: each layer is made from the ones below, some steps in a machine and with a fluid. */
    private static Books tree(long seed) { return tree(seed, LAYERS, true); }

    /** Each recipe takes two or three parts from the layer below and the rest from raw materials, as in GregTech's circuits. */
    private static Books tree(long seed, int layers, boolean circuits) {
        Random random = new Random(seed);
        Books b = new Books();
        List<String> below = new ArrayList<>();
        for (int i = 0; i < RAWS; i++) below.add("raw" + i);
        List<String> last = below;
        for (int layer = 1; layer <= layers; layer++) {
            List<String> made = new ArrayList<>();
            for (int i = 0; i < PER_LAYER; i++) {
                String id = "l" + layer + "_" + i;
                List<Ingredient> inputs = new ArrayList<>();
                int count = 3 + random.nextInt(6);
                int parts = layer == 1 ? 0 : 2 + random.nextInt(2);
                for (int k = 0; k < count; k++) {
                    List<String> from = k < parts ? last : below.subList(0, RAWS);
                    inputs.add(in(1 + random.nextInt(4), from.get(random.nextInt(from.size()))));
                }
                List<ResAmount> extras = new ArrayList<>();
                if (random.nextBoolean()) inputs.add(new Ingredient(List.of(ResKey.fluid("fluid" + random.nextInt(5))), 144L * (1 + random.nextInt(7))));
                if (random.nextInt(3) == 0 && circuits) {
                    String circuit = "circuit" + random.nextInt(24);
                    inputs.add(in(1, circuit));
                    extras.add(amount(circuit, 1));
                }
                boolean machine = random.nextInt(3) > 0;
                b.add(new Recipe(id, amount(id, 1 + random.nextInt(4)), inputs, extras, machine ? "machine" + random.nextInt(8) : "", !machine));
                made.add(id);
            }
            below.addAll(made);
            last = made;
        }
        return b;
    }

    private static Stock plenty() {
        return key -> key.kind() == ResKey.Kind.FLUID || key.id().startsWith("raw") ? 1_000_000_000_000_000L : key.id().startsWith("circuit") ? 1 : 0;
    }

    @Test void deepTreePlansQuickly() {
        String top = "l" + LAYERS + "_0";
        for (long seed = 1; seed <= 5; seed++) {
            Books b = tree(seed);
            long start = System.nanoTime();
            Plan plan = Planner.plan(key(top), 1_000, plenty(), b.book());
            long ms = (System.nanoTime() - start) / 1_000_000;
            System.out.printf("seed %d: %d steps, %,d runs, plan in %d ms, missing %s%n", seed, plan.steps().size(), plan.stepCount(), ms, plan.missing());
            assertFalse(plan.gaveUp(), "the search gave up");
            assertTrue(ms < 5_000, "planning took " + ms + " ms");
        }
    }

    /** One circuit in storage is enough, as it comes back after every run. */
    @Test void circuitIsNotUsedUp() {
        Books b = new Books();
        b.add(new Recipe("plate", amount("plate", 1), List.of(in(1, "ingot"), in(1, "circuit1")), List.of(amount("circuit1", 1)), "press", false));
        Plan plan = Planner.plan(key("plate"), 1_000, stock("ingot", 1_000, "circuit1", 1), b.book());
        assertEquals(Map.of(), plan.missing(), "the circuit comes back after each run");
        assertTrue(plan.canStart());
    }

    @Test void circuitsInATreeAreNotUsedUp() {
        Plan plan = Planner.plan(key("l" + LAYERS + "_0"), 1_000, plenty(), tree(3).book());
        assertTrue(plan.missing().keySet().stream().noneMatch(k -> k.id().startsWith("circuit")), "missing " + plan.missing());
    }

    @Test void trillionsDoNotOverflow() {
        Books b = new Books();
        b.machine("ingot", "furnace", "ingot", 1, in(1, "ore"));
        b.craft("block", "block", 1, in(9, "ingot"));
        long want = 100_000_000_000L;
        Plan plan = Planner.plan(key("block"), want, stock("ore", want * 9), b.book());
        assertTrue(plan.canStart(), plan.missing().toString());
        assertEquals(Map.of(key("ore"), want * 9), plan.used());
        assertEquals(want * 10, plan.stepCount());
    }

    /** How fast one job sends work with the best computer, when machines never run out. */
    @Test void topComputerKeepsMachinesBusy() {
        Books b = new Books();
        b.machine("ingot", "furnace", "ingot", 1, in(1, "ore"));
        Plan plan = Planner.plan(key("ingot"), 100_000, stock("ore", 100_000), b.book());
        Job job = new Job(plan, plan.used());
        TestHost host = new TestHost();
        int ticks = 0;
        // 40 operations a tick is what one job gets, and 49 is three compute cards with 16 units each and the board.
        for (; ticks < 1_000_000 && !job.isDone(); ticks++) {
            job.advance(40, 49, host);
            host.tickMachines();
        }
        System.out.printf("100,000 runs of one step in %,d ticks: %.0f a tick%n", ticks, 100_000.0 / ticks);
        assertTrue(job.isDone());
        assertTrue(100_000.0 / ticks >= 64, "only " + 100_000.0 / ticks + " runs a tick");
    }

    /** A machine that takes many runs at once gets them in one call, not one call a run. */
    @Test void runsGoToMachinesInBatches() {
        Books b = new Books();
        b.machine("ingot", "furnace", "ingot", 1, in(1, "ore"));
        Plan plan = Planner.plan(key("ingot"), 1_000, stock("ore", 1_000), b.book());
        Job job = new Job(plan, plan.used());
        int[] calls = {0};
        TestHost host = new TestHost() {
            @Override public long send(Recipe recipe, long runs) {
                calls[0]++;
                for (long i = 0; i < runs; i++) super.send(recipe);
                return runs;
            }
        };
        for (int tick = 0; tick < 1_000 && !job.isDone(); tick++) {
            job.advance(320, 49, host);
            host.tickMachines();
        }
        assertTrue(job.isDone());
        assertTrue(calls[0] <= 30, calls[0] + " calls for 1,000 runs");
    }

    @Test void deepTreeRunsToTheEnd() {
        Books b = tree(2, 12, true);
        Plan plan = Planner.plan(key("l12_0"), 1, plenty(), b.book());
        assertTrue(plan.canStart(), plan.missing().toString());
        Map<ResKey, Long> reserved = new HashMap<>(plan.used());
        Job job = new Job(plan, reserved);
        TestHost host = new TestHost();
        int ticks = 0;
        for (; ticks < 1_000_000 && !job.isDone(); ticks++) {
            job.advance(40, 49, host);
            host.tickMachines();
        }
        System.out.printf("tree of %d steps and %,d runs in %,d ticks%n", plan.steps().size(), plan.stepCount(), ticks);
        assertTrue(job.isDone(), "job never finished");
        assertEquals(TestHost.expected(plan), TestHost.clean(host.stored));
    }
}
