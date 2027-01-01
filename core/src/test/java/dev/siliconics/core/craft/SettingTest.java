package dev.siliconics.core.craft;

import static dev.siliconics.core.craft.Books.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.siliconics.core.ResKey;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

/** A machine's setting stands in a recipe as an input, is taken out of it and must never be planned for. */
class SettingTest {
    private static final ToIntFunction<ResKey> DIAL = k -> k.id().startsWith("dial") ? Integer.parseInt(k.id().substring("dial".length())) : 0;

    private static Recipe press(List<Ingredient> inputs, String... back) {
        return new Recipe("plate", amount("plate", 1), inputs, java.util.Arrays.stream(back).map(id -> amount(id, 1)).toList(), "press", false);
    }

    @Test void theSettingLeavesInputsAndExtras() {
        Recipe r = press(List.of(in(2, "ingot"), in(1, "dial3")), "dial3").apart(DIAL);
        assertEquals(3, r.setting());
        assertEquals(3, r.asks());
        assertEquals(List.of(in(2, "ingot")), r.inputs());
        assertEquals(List.of(), r.extras());
    }

    @Test void otherThingsThatComeBackStay() {
        Recipe r = press(List.of(in(1, "mould"), in(1, "dial2")), "mould", "dial2", "slag").apart(DIAL);
        assertEquals(List.of(in(1, "mould")), r.inputs());
        assertEquals(List.of(amount("mould", 1), amount("slag", 1)), r.extras());
    }

    @Test void noSettingAsksForNone() {
        Recipe r = press(List.of(in(2, "ingot"))).apart(DIAL);
        assertEquals(0, r.setting());
        assertEquals(List.of(in(2, "ingot")), r.inputs());
    }

    @Test void twoNumbersCannotBeSet() {
        Recipe whole = press(List.of(in(1, "dial1"), in(1, "dial2")));
        assertSame(whole, whole.apart(DIAL));
        assertEquals(Recipe.LEAVE, whole.setting());
    }

    @Test void theNetworkIsNotAskedForTheSetting() {
        Books b = new Books();
        b.add(press(List.of(in(2, "ingot"), in(1, "dial1")), "dial1").apart(DIAL));
        Plan plan = Planner.plan(key("plate"), 5, stock("ingot", 10), b.book());
        assertTrue(plan.canStart());
        assertEquals(Map.of(key("ingot"), 10L), plan.used());
        assertEquals(1, plan.steps().getFirst().recipe().setting());
    }

    @Test void theNumberSurvivesAMissingPlanAndTheTotals() {
        Books b = new Books();
        b.add(press(List.of(in(2, "ingot"), in(1, "dial4"))).apart(DIAL));
        b.machine("ingot", "furnace", "ingot", 1, in(1, "ore"));
        Plan plan = Planner.plan(key("plate"), 3, stock("ore", 2), b.book());
        assertFalse(plan.canStart());
        assertEquals(Map.of(key("ore"), 4L), plan.missing());
        assertEquals(4, plan.steps().stream().filter(s -> s.recipe().id().equals("plate")).findFirst().orElseThrow().recipe().setting());
    }

    @Test void aRecipeOfNothingButASettingIsFree() {
        Books b = new Books();
        b.add(press(List.of(in(1, "dial5")), "dial5").apart(DIAL));
        Plan plan = Planner.plan(key("plate"), 3, stock(), b.book());
        assertTrue(plan.canStart());
        assertEquals(5, plan.steps().getFirst().recipe().setting());
    }
}
