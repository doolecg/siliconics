package dev.siliconics.core.quantum;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class QuantumTest {
    private static final QuantumSettings SETTINGS = QuantumSettings.DEFAULT;

    @Test void oneFaultOneLoss() {
        Qpu qpu = Qpu.fresh(100).step(true, true);
        for (int tick = 0; tick < 50; tick++) qpu = qpu.step(true, false);
        assertEquals(90, qpu.qubits());
        for (int tick = 0; tick < 50; tick++) qpu = qpu.step(false, false);
        assertEquals(90, qpu.qubits());
        qpu = qpu.step(true, true).step(true, false);
        assertEquals(81, qpu.qubits());
    }
    @Test void idleFaultCostsNothing() {
        Qpu qpu = Qpu.fresh(100).step(false, false).step(false, false);
        assertEquals(100, qpu.qubits());
        // A fault that began while idle is still the same fault if work is asked for during it.
        assertEquals(100, qpu.step(true, false).qubits());
    }
    @Test void lossRoundsUpAndRepairRestores() {
        Qpu qpu = Qpu.fresh(5).step(true, false);
        assertEquals(4, qpu.qubits());
        assertTrue(qpu.damaged());
        assertEquals(5, qpu.repaired().qubits());
        assertFalse(qpu.repaired().damaged());
    }
    @Test void linkSpeedFollowsQubits() {
        assertEquals(64_000, Qpu.linkMbps(64, SETTINGS));
        assertEquals(0, Qpu.linkMbps(0, SETTINGS));
    }

    @Test void costFollowsRarity() {
        assertEquals(new Cost(4, 1_000_000), Matter.cost(Rarity.COMMON, SETTINGS));
        assertEquals(new Cost(16, 4_000_000), Matter.cost(Rarity.UNCOMMON, SETTINGS));
        assertEquals(new Cost(64, 16_000_000), Matter.cost(Rarity.RARE, SETTINGS));
        assertEquals(new Cost(256, 64_000_000), Matter.cost(Rarity.EPIC, SETTINGS));
    }
    @Test void packCostWins() {
        assertEquals(new Cost(7, 2_000_000), Matter.cost(Rarity.EPIC, new Cost(7, 2_000_000), SETTINGS));
        assertEquals(new Cost(9_000, 900_000_000), Matter.cost(Rarity.COMMON, new Cost(9_000, 900_000_000), SETTINGS));
    }
    @Test void storageBlockCostsNineItems() {
        assertEquals(new Cost(36, 9_000_000), Matter.cost(Rarity.COMMON, null, true, SETTINGS));
        assertEquals(new Cost(4, 1_000_000), Matter.cost(Rarity.COMMON, null, false, SETTINGS));
        assertEquals(new Cost(7, 2_000_000), Matter.cost(Rarity.COMMON, new Cost(7, 2_000_000), true, SETTINGS));
    }
    @Test void packCostCannotGoBelowTheFloor() {
        assertEquals(new Cost(1, 1_000_000), Matter.cost(Rarity.EPIC, new Cost(0, 0), SETTINGS));
        assertEquals(new Cost(1, 1_000_000), Matter.cost(Rarity.EPIC, new Cost(-5, 999_999), SETTINGS));
    }
    @Test void condenserTakes256ItemsForAPellet() {
        assertEquals(0, Matter.pellets(255, SETTINGS));
        assertEquals(1, Matter.pellets(256, SETTINGS));
        assertEquals(3, Matter.pellets(1_000, SETTINGS));
        assertEquals(232, Matter.leftover(1_000, SETTINGS));
    }
    @Test void scanUsesSixtyFour() {
        assertFalse(Matter.canScan(63, SETTINGS));
        assertTrue(Matter.canScan(64, SETTINGS));
        assertEquals(64, SETTINGS.scanItems());
    }
    @Test void matterLoopLosesValue() {
        QuantumSettings cheapest = new QuantumSettings(2, 1, new Cost(0, 0), new Cost(0, 0), new Cost(0, 0),
                new Cost(0, 0), 1_000);
        for (QuantumSettings s : new QuantumSettings[] {SETTINGS, cheapest}) {
            for (Rarity rarity : Rarity.values()) {
                for (Cost cost : new Cost[] {Matter.cost(rarity, s), Matter.cost(rarity, new Cost(0, 0), s)}) {
                    // One made item, crushed back, is worth less than the single cheapest pellet it cost.
                    assertEquals(0, Matter.pellets(1, s));
                    assertTrue(cost.pellets() >= 1 && cost.fe() >= 1_000_000);
                    for (long made : new long[] {1, 64, 256, 10_000}) {
                        assertTrue(Matter.pellets(made, s) < made * cost.pellets(), rarity + " " + made);
                    }
                }
            }
        }
    }
    @Test void condenserRatioThatWouldBreakEvenIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> new QuantumSettings(1, 64, new Cost(4, 1_000_000),
                new Cost(16, 4_000_000), new Cost(64, 16_000_000), new Cost(256, 64_000_000), 1_000));
    }
    @Test void bannedItemRefused() {
        assertTrue(Matter.makeable(false, false, false));
        assertFalse(Matter.makeable(true, false, false));
        assertFalse(Matter.makeable(false, true, false));
        assertFalse(Matter.makeable(false, false, true));
    }
}
