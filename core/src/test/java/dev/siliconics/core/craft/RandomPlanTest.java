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

class RandomPlanTest {
    @Test void everyCompletePlanRunsAndBalances() {
        int complete = 0;
        for (int seed = 0; seed < 4000; seed++) {
            Random random = new Random(seed);
            Books books = randomBook(random);
            Map<ResKey, Long> stock = new HashMap<>();
            for (int i = 0; i < 10; i++) if (random.nextInt(3) == 0) stock.put(key("k" + i), 1L + random.nextInt(60));
            ResKey want = key("k" + random.nextInt(10));
            long amount = 1 + random.nextInt(30);
            Plan plan = random.nextBoolean()
                    ? Planner.plan(want, amount, stock(stock), books.book())
                    : Planner.cheapest(want, amount, stock(stock), books.book(), r -> r.inputs().size());
            String about = "seed " + seed;
            plan.used().forEach((k, v) -> assertTrue(v <= stock.getOrDefault(k, 0L), about + " uses more " + k + " than stored"));
            if (!plan.canStart()) continue;
            complete++;
            checkOrder(plan, about);

            Job job = new Job(plan, plan.used());
            TestHost host = new TestHost();
            host.slots = 1 + random.nextInt(4);
            host.workers.clear();
            for (int i = random.nextInt(4); i >= 0; i--) host.workers.add(new TestHost.Bench(i, random.nextInt(6)));
            List<Worker> all = List.copyOf(host.workers);
            int width = 1 + random.nextInt(4);
            for (int tick = 0; tick < 20_000 && !job.isDone(); tick++) {
                host.full = random.nextInt(8) == 0;
                // Fabricators break and come back while they work.
                if (random.nextInt(20) == 0) {
                    host.workers.clear();
                    for (Worker w : all) if (random.nextInt(3) > 0) host.workers.add(w);
                }
                host.busy = random.nextInt(3) == 0 ? "m" + random.nextInt(3) : null;
                host.advance(job, random.nextInt(100), width);
                job.held().forEach((k, v) -> assertTrue(v > 0, about + " spent " + k + " twice"));
                if (random.nextInt(3) == 0) host.tickMachines();
                if (random.nextInt(10) == 0) job = Job.load(job.save());
            }
            assertTrue(job.isDone(), about + " never finished");
            assertEquals(TestHost.expected(plan), TestHost.clean(host.stored), about);
            assertTrue(host.stored.getOrDefault(want, 0L) >= amount + plan.used().getOrDefault(want, 0L), about + " came up short");
        }
        assertTrue(complete > 500, "only " + complete + " plans were complete");
    }

    /** Running the steps one after another must never use an item that is not there yet. */
    private static void checkOrder(Plan plan, String about) {
        Map<ResKey, Long> held = new HashMap<>(plan.used());
        for (Step step : plan.steps()) {
            Recipe r = step.recipe();
            for (long run = 0; run < step.times(); run++) {
                for (Ingredient in : r.inputs()) {
                    long left = held.merge(in.options().getFirst(), -in.count(), Long::sum);
                    assertTrue(left >= 0, about + " runs " + r.id() + " too early");
                }
                held.merge(r.result().key(), r.result().amount(), Long::sum);
                for (ResAmount extra : r.extras()) held.merge(extra.key(), extra.amount(), Long::sum);
            }
        }
    }

    private static Books randomBook(Random random) {
        Books books = new Books();
        int recipes = 4 + random.nextInt(14);
        for (int i = 0; i < recipes; i++) {
            List<Ingredient> inputs = new ArrayList<>();
            int count = 1 + random.nextInt(3);
            for (int j = 0; j < count; j++) {
                List<ResKey> options = new ArrayList<>();
                options.add(key("k" + random.nextInt(10)));
                if (random.nextInt(4) == 0) options.add(key("k" + random.nextInt(10)));
                inputs.add(new Ingredient(options, 1 + random.nextInt(3)));
            }
            List<ResAmount> extras = random.nextInt(5) == 0
                    ? List.of(amount("k" + random.nextInt(10), 1 + random.nextInt(2))) : List.of();
            boolean table = random.nextInt(3) != 0;
            books.add(new Recipe("r" + i, amount("k" + random.nextInt(10), 1 + random.nextInt(4)), inputs, extras,
                    table ? "" : "m" + random.nextInt(3), table));
        }
        return books;
    }
}
