package dev.siliconics.core.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DiagnoseTest {
    private static final Demand NEED = new Demand(100, 1_000, 100);

    private static Advice worst(double ops, double ram, double watts, double celsius) {
        return Diagnose.worst(new Capacity(ops, ram, watts), NEED, celsius).orElseThrow();
    }

    @Test void namesCpuWhenCpuShort() {
        Advice a = worst(40, 900, 100, 40);
        assertEquals(Part.CPU, a.part());
        assertEquals(40, a.have());
        assertEquals(100, a.need());
        assertEquals(.4, a.speed());
        assertEquals("siliconics.advice.add_cpu", a.suggestion());
    }
    @Test void namesRamWhenRamShort() { assertEquals(Part.RAM, worst(90, 200, 100, 40).part()); }
    @Test void namesPowerWhenThereIsNone() {
        Advice a = worst(10, 10, 0, 40);
        assertEquals(Part.POWER, a.part());
        assertEquals(0, a.speed());
    }
    @Test void namesCoolingWhenHot() {
        Advice a = worst(100, 1_000, 100, 100);
        assertEquals(Part.COOLING, a.part());
        assertEquals(.25, a.speed());
        assertEquals(100, a.have());
        assertEquals(85, a.need());
    }
    @Test void namesTheMissingComputer() {
        assertEquals(Part.COMPUTER, Diagnose.worst(null, NEED, 20).orElseThrow().part());
    }
    @Test void silentWhenFine() {
        assertTrue(Diagnose.worst(new Capacity(100, 1_000, 100), NEED, 85).isEmpty());
        assertTrue(Diagnose.worst(new Capacity(0, 0, 0), new Demand(0, 0, 0), 20).isEmpty());
    }
}
