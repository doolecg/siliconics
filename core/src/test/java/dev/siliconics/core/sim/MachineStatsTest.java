package dev.siliconics.core.sim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MachineStatsTest {
    static final PartSpec BOARD = new PartSpec("board", PartType.BOARD, 2, Map.of("slots.cpu", 1.0,
            "slots.ram", 2.0, "slots.psu", 1.0, "slots.cooler", 1.0, "slots.drive", 1.0, "slots.gpu", 1.0));
    static final PartSpec CPU = new PartSpec("cpu", PartType.CPU, 1, Map.of("cores", 2.0, "ghz", 2.0, "watts", 65.0));
    static final PartSpec RAM = new PartSpec("ram", PartType.RAM, 1, Map.of("gb", 4.0, "watts", 5.0));
    static final PartSpec PSU = new PartSpec("psu", PartType.PSU, 1, Map.of("watts", 300.0));
    static final PartSpec COOLER = new PartSpec("cooler", PartType.COOLER, 1, Map.of("cooling", 90.0));
    static final PartSpec DRIVE = new PartSpec("hdd", PartType.DRIVE, 1, Map.of("gb", 8.0, "watts", 8.0));

    private static MachineStats of(PartSpec... parts) { return MachineStats.of(Arrays.asList(parts)); }
    private static List<PartSpec> working() { return new ArrayList<>(List.of(BOARD, CPU, RAM, PSU)); }

    @Test void statsAddUp() {
        MachineStats s = of(BOARD, CPU, RAM, RAM, PSU, COOLER, DRIVE);
        assertTrue(s.on());
        assertNull(s.problem());
        assertEquals(40, s.operationsPerTick());
        assertEquals(8_000, s.ramMb());
        assertEquals(8, s.driveGb());
        assertEquals(83, s.drawWatts());
        assertEquals(300, s.supplyWatts());
        assertEquals(90, s.coolingWatts());
        assertEquals(new Capacity(40, 8_000, 300), s.capacity(1_000));
        assertEquals(new Capacity(40, 8_000, 50), s.capacity(50));
    }
    @Test void boardLimitsSlots() {
        List<PartSpec> parts = working();
        parts.add(CPU);
        MachineStats s = MachineStats.of(parts);
        assertFalse(s.on());
        assertEquals("siliconics.problem.too_many.cpu", s.problem());
    }
    @Test void boardRefusesNewerParts() {
        PartSpec fast = new PartSpec("cpu3", PartType.CPU, 3, CPU.stats());
        assertEquals("siliconics.problem.part_too_new", of(BOARD, fast, RAM, PSU).problem());
    }
    @Test void m2DriveNeedsAnM2Slot() {
        PartSpec nvme = new PartSpec("nvme", PartType.DRIVE, 2, Map.of("gb", 256.0, "m2", 1.0));
        assertEquals("siliconics.problem.too_many.m2", of(BOARD, CPU, RAM, PSU, nvme).problem());
    }
    @Test void noCpuMeansOff() {
        MachineStats s = of(BOARD, RAM, PSU);
        assertFalse(s.on());
        assertEquals("siliconics.problem.no_cpu", s.problem());
        assertEquals(new Capacity(0, 0, 0), s.capacity(1_000));
    }
    @Test void boardRamAndPowerSupplyAreNeeded() {
        assertEquals("siliconics.problem.no_board", of(CPU, RAM, PSU).problem());
        assertEquals("siliconics.problem.no_ram", of(BOARD, CPU, PSU).problem());
        assertEquals("siliconics.problem.no_psu", of(BOARD, CPU, RAM).problem());
        assertEquals("siliconics.problem.too_many.board", of(BOARD, BOARD, CPU, RAM, PSU).problem());
    }
}
