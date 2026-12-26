package dev.siliconics.core.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class SimRulesTest {
    private static Capacity have(double ops, double ram, double watts) { return new Capacity(ops, ram, watts); }
    private static Demand need(double ops, double ram, double watts) { return new Demand(ops, ram, watts); }

    @Test void enoughIsFullSpeed() {
        assertEquals(1, Load.speed(have(10, 10, 10), need(10, 10, 10)));
        assertEquals(1, Load.speed(have(50, 50, 50), need(10, 10, 10)));
    }
    @Test void halfCpuIsHalfSpeed() { assertEquals(.5, Load.speed(have(5, 10, 10), need(10, 10, 10))); }
    @Test void lowerOfCpuAndRamWins() { assertEquals(.25, Load.speed(have(5, 2.5, 10), need(10, 10, 10))); }
    @Test void neverBelowFivePercent() {
        assertEquals(.05, Load.speed(have(0, 0, 10), need(1, 1, 1)));
        assertEquals(.05, Load.speed(have(1, 1, 10), need(1000, 1, 1)));
        assertEquals(.05, Load.speed(have(1, 10, 10), need(1000, 1, 1), 100, SimSettings.DEFAULT));
    }
    @Test void noComputerIsTenPercent() { assertEquals(.1, Load.speed(null, need(1, 1, 1))); }
    @Test void shortPowerSlowsButNoPowerStops() {
        assertEquals(.5, Load.speed(have(10, 10, 30), need(10, 10, 60)));
        assertEquals(.05, Load.speed(have(10, 10, .001), need(10, 10, 60)));
        assertEquals(0, Load.speed(have(10, 10, 0), need(10, 10, 60)));
    }
    @Test void nothingAskedIsFullSpeed() { assertEquals(1, Load.speed(have(0, 0, 0), need(0, 0, 0))); }

    @Test void heatSlowsFrom85() {
        assertEquals(1, Heat.factor(85));
        assertEquals(.625, Heat.factor(92.5), 1e-9);
        assertEquals(.25, Heat.factor(100));
        assertEquals(.25, Heat.factor(140));
    }
    @Test void weakCoolingHeatsUpAndStopsAtTheCeiling() {
        double warm = Heat.step(20, 100, 60, 20, 10);
        assertEquals(22, warm, 1e-9);
        assertEquals(110, Heat.step(warm, 100, 60, 20, 1_000_000));
    }
    @Test void strongCoolingFallsToRoomTemperatureAndNoLower() {
        assertEquals(88, Heat.step(90, 60, 100, 20, 10), 1e-9);
        assertEquals(20, Heat.step(90, 0, 100, 20, 1_000_000));
    }
    @Test void timeCannotRunBackwards() {
        assertThrows(IllegalArgumentException.class, () -> Heat.step(20, 1, 1, 20, -1));
    }

    @Test void idleCardSlowsToForty() {
        int ticks = CardClock.next(5, false);
        assertEquals(10, ticks);
        for (int i = 0; i < 5; i++) ticks = CardClock.next(ticks, false);
        assertEquals(40, ticks);
    }
    @Test void movingCardReturnsToFive() { assertEquals(5, CardClock.next(40, true)); }

    @Test void demandCountsMovesStepsTypesAndPlans() {
        Demand d = Demand.of(3, 2, 500, 2, 100, 60, SimSettings.DEFAULT);
        assertEquals(43, d.operations());
        assertEquals(500 + 128 + 100, d.ramMb());
        assertEquals(60, d.watts());
    }
}
