package dev.siliconics.core.craft;

import static dev.siliconics.core.craft.Books.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import org.junit.jupiter.api.Test;

class PlannerTest {
    private static Books pistons() {
        Books b = new Books();
        b.craft("planks", "planks", 4, in(1, "log"));
        b.craft("piston", "piston", 1, in(3, "planks"), in(4, "cobble"), in(1, "iron"), in(1, "redstone"));
        return b;
    }

    private static Books metal() {
        Books b = new Books();
        b.craft("block", "block", 1, in(9, "ingot"));
        b.craft("unblock", "ingot", 9, in(1, "block"));
        return b;
    }

    @Test void pistonPlanMatchesDesignPage() {
        Plan plan = Planner.plan(key("piston"), 64,
                stock("planks", 64, "log", 32, "cobble", 256, "iron", 64, "redstone", 64), pistons().book());
        assertEquals(map("planks", 64, "log", 32, "cobble", 256, "iron", 64, "redstone", 64), plan.used());
        assertEquals(map("planks", 128, "piston", 64), plan.crafted());
        assertEquals(Map.of(), plan.missing());
        assertEquals(List.of("planks", "piston"), plan.steps().stream().map(s -> s.recipe().id()).toList());
        assertEquals(96, plan.stepCount());
        assertEquals(66, plan.ramMb());
        assertTrue(plan.canStart());
    }

    /** An ore line: ore and a gas become a slurry, and that becomes a crystal. */
    @Test void chemicalsPlanLikeEverythingElse() {
        var acid = ResKey.gas("mod:acid");
        var slurry = ResKey.gas("mod:slurry");
        Books b = new Books();
        b.add(new Recipe("dissolve", new ResAmount(slurry, 1_000), List.of(in(1, "ore"), new Ingredient(List.of(acid), 100)), List.of(), "Dissolver", false));
        b.add(new Recipe("grow", new ResAmount(key("crystal"), 1), List.of(new Ingredient(List.of(slurry), 200)), List.of(), "Crystalliser", false));
        Plan plan = Planner.plan(key("crystal"), 10, stock(Map.of(key("ore"), 2L, acid, 150L)), b.book());
        assertEquals(Map.of(acid, 50L), plan.missing());
        plan = Planner.plan(key("crystal"), 10, stock(Map.of(key("ore"), 2L, acid, 200L)), b.book());
        assertTrue(plan.canStart());
        assertEquals(Map.of(key("ore"), 2L, acid, 200L), plan.used());
    }

    @Test void usesStockFirst() {
        Books b = new Books();
        b.craft("planks", "planks", 4, in(1, "log"));
        b.craft("stick", "stick", 4, in(2, "planks"));
        Plan plan = Planner.plan(key("stick"), 4, stock("planks", 10, "log", 10, "stick", 100), b.book());
        assertEquals(map("planks", 2), plan.used());
        assertEquals(map("stick", 4), plan.crafted(), "asking for sticks makes new ones");
    }

    @Test void recipeLoopEnds() {
        Plan nothing = Planner.plan(key("ingot"), 9, stock(), metal().book());
        assertFalse(nothing.gaveUp());
        assertEquals(map("block", 1), nothing.missing());

        Plan noBlocks = Planner.plan(key("block"), 2, stock(), metal().book());
        assertEquals(map("ingot", 18), noBlocks.missing());

        Plan stuck = Planner.plan(key("ingot"), 9, stock("ingot", 9), metal().book());
        assertFalse(stuck.gaveUp());
        assertFalse(stuck.missing().isEmpty(), "turning your own ingots round in a circle makes none");

        Plan fromStock = Planner.plan(key("ingot"), 9, stock("block", 1), metal().book());
        assertEquals(Map.of(), fromStock.missing());
        assertEquals(map("block", 1), fromStock.used());
    }

    @Test void loopThatGainsWorksFromOneSeed() {
        Books b = new Books();
        b.craft("copy", "template", 2, in(1, "template"), in(7, "diamond"));
        Plan plan = Planner.plan(key("template"), 10, stock("template", 1, "diamond", 70), b.book());
        assertEquals(Map.of(), plan.missing());
        assertEquals(map("template", 1, "diamond", 70), plan.used());
        assertEquals(10, plan.stepCount());

        Plan noSeed = Planner.plan(key("template"), 10, stock("diamond", 70), b.book());
        assertEquals(map("template", 1), noSeed.missing());

        Plan noDiamonds = Planner.plan(key("template"), 10, stock("template", 1), b.book());
        assertEquals(map("diamond", 70), noDiamonds.missing());
    }

    @Test void missingIsListed() {
        Plan plan = Planner.plan(key("piston"), 64, stock("planks", 64, "cobble", 256, "redstone", 64), pistons().book());
        assertEquals(map("log", 32, "iron", 64), plan.missing());
        assertFalse(plan.canStart());
    }

    @Test void secondRecipeUsedWhenFirstFails() {
        Books b = new Books();
        b.craft("torch_coal", "torch", 4, in(1, "coal"), in(1, "stick"));
        b.craft("torch_char", "torch", 4, in(1, "charcoal"), in(1, "stick"));
        Plan plan = Planner.plan(key("torch"), 8, stock("charcoal", 2, "stick", 2), b.book());
        assertEquals(Map.of(), plan.missing());
        assertEquals(List.of("torch_char"), plan.steps().stream().map(s -> s.recipe().id()).toList());
    }

    @Test void recipesAndOptionsAreMixedWhenNeitherIsEnough() {
        Books b = new Books();
        b.craft("oak", "planks", 4, in(1, "oak_log"));
        b.craft("birch", "planks", 4, in(1, "birch_log"));
        b.craft("chest", "chest", 1, in(8, "planks"));
        Plan plan = Planner.plan(key("chest"), 7, stock("oak_log", 10, "birch_log", 4), b.book());
        assertEquals(Map.of(), plan.missing());
        assertEquals(map("oak_log", 10, "birch_log", 4), plan.used());

        Books o = new Books();
        o.craft("bench", "bench", 1, in(4, "oak_planks", "birch_planks"));
        Plan mixed = Planner.plan(key("bench"), 3, stock("oak_planks", 6, "birch_planks", 6), o.book());
        assertEquals(Map.of(), mixed.missing());
        assertEquals(map("oak_planks", 6, "birch_planks", 6), mixed.used());
        assertEquals(3, TestHost.expected(mixed).get(key("bench")));
    }

    @Test void competingInputsStillGetAsFarAsTheStockAllows() {
        Books b = new Books();
        b.craft("a", "a", 1, in(1, "x"));
        b.craft("b", "b", 1, in(1, "x"));
        b.craft("ab", "ab", 1, in(1, "a"), in(1, "b"));
        assertEquals(Map.of(), Planner.plan(key("ab"), 5, stock("x", 10), b.book()).missing());
        assertEquals(map("x", 2), Planner.plan(key("ab"), 6, stock("x", 10), b.book()).missing());
    }

    @Test void bucketsComeBack() {
        Books b = new Books();
        b.machine("milk", "milker", "milk", 1, in(1, "bucket"));
        b.add(new Recipe("cake", amount("cake", 1), List.of(in(3, "milk"), in(3, "wheat")),
                List.of(amount("bucket", 3)), "", true));
        Plan plan = Planner.plan(key("cake"), 4, stock("bucket", 3, "wheat", 12), b.book());
        assertEquals(Map.of(), plan.missing());
        assertEquals(map("bucket", 3, "wheat", 12), plan.used());
        assertEquals(map("cake", 4, "bucket", 3), TestHost.expected(plan));

        Plan short1 = Planner.plan(key("cake"), 4, stock("bucket", 1, "wheat", 12), b.book());
        assertEquals(map("bucket", 2), short1.missing());
    }

    @Test void overProductionIsShared() {
        Books b = new Books();
        b.craft("planks", "planks", 4, in(1, "log"));
        b.craft("stick", "stick", 4, in(2, "planks"));
        b.craft("pick", "pick", 1, in(3, "planks"), in(2, "stick"));
        Plan plan = Planner.plan(key("pick"), 2, stock("log", 10), b.book());
        assertEquals(map("log", 2), plan.used());
        assertEquals(map("planks", 8, "stick", 4, "pick", 2), plan.crafted());
    }

    @Test void tenThousandStepPlanUnderOneSecond() {
        Books b = new Books();
        List<Ingredient> top = new ArrayList<>();
        for (int c = 0; c < 100; c++) {
            for (int d = 0; d < 100; d++) {
                b.craft(c + "_" + d, "i" + c + "_" + d, 1, in(1, d == 99 ? "ore" : "i" + c + "_" + (d + 1)));
            }
            top.add(in(1, "i" + c + "_0"));
        }
        b.craft("top", "top", 1, top.toArray(Ingredient[]::new));
        Plan plan = assertTimeout(Duration.ofSeconds(1),
                () -> Planner.plan(key("top"), 1, stock("ore", 100), b.book()));
        assertEquals(10_001, plan.steps().size());
        assertEquals(10_065, plan.ramMb());
        assertEquals(Map.of(), plan.missing());
    }

    @Test void deepShortageDoesNotBlowUp() {
        Books b = new Books();
        for (int d = 0; d < 40; d++) {
            b.craft("a" + d, "i" + d, 1, in(1, "filler"), in(2, "i" + (d + 1)));
            b.craft("b" + d, "i" + d, 1, in(3, "i" + (d + 1)));
        }
        Plan plan = assertTimeout(Duration.ofSeconds(5),
                () -> Planner.plan(key("i0"), 1, stock("filler", 1000), b.book()));
        assertTrue(plan.gaveUp() || !plan.missing().isEmpty());
        assertFalse(plan.canStart());
    }

    @Test void absurdRequestGivesUpInsteadOfOverflowing() {
        Plan plan = Planner.plan(key("block"), Long.MAX_VALUE, stock(), metal().book());
        assertTrue(plan.gaveUp());
        assertFalse(plan.canStart());
    }

    @Test void cheapestPicksLowestCost() {
        Books b = new Books();
        b.craft("dear", "gear", 1, in(4, "iron"));
        b.craft("indirect", "gear", 1, in(1, "rod"));
        b.craft("rod", "rod", 1, in(1, "iron"));
        Map<String, Double> cost = Map.of("dear", 50.0, "indirect", 5.0, "rod", 5.0);
        Stock stock = stock("iron", 100);
        assertEquals("dear", Planner.plan(key("gear"), 3, stock, b.book()).steps().getFirst().recipe().id());
        Plan plan = Planner.cheapest(key("gear"), 3, stock, b.book(), r -> cost.get(r.id()));
        assertEquals(List.of("rod", "indirect"), plan.steps().stream().map(s -> s.recipe().id()).toList());
    }

    @Test void cheapestAllowsForWholeRuns() {
        Books b = new Books();
        b.craft("bulk", "nail", 64, in(1, "ingot"));
        b.craft("one", "nail", 1, in(1, "scrap"));
        Map<String, Double> cost = Map.of("bulk", 10.0, "one", 1.0);
        Plan plan = Planner.cheapest(key("nail"), 1, stock("ingot", 5, "scrap", 5), b.book(), r -> cost.get(r.id()));
        assertEquals("one", plan.steps().getFirst().recipe().id());
    }

    @Test void interruptedPlanningStops() {
        Thread.currentThread().interrupt();
        assertThrows(CancellationException.class,
                () -> Planner.plan(key("piston"), 1, stock(), pistons().book()));
        assertFalse(Thread.interrupted());
    }
}
