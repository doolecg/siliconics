package dev.siliconics.core.storage;

import static dev.siliconics.core.storage.Rig.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RaidArrayTest {
    private final Rig rig = new Rig();
    private static final long ONE = 4_000_000;

    private static void fail(Rig r, RaidArray a, int slot) { r.member(a, slot).fail(); }

    private void expectCapacity(RaidLevel level, int drives, long usableDrives) {
        RaidArray a = rig.array(level, drives);
        assertEquals(usableDrives * ONE, a.capacityKb());
        assertEquals(usableDrives * 4_000, a.insert(STONE, Long.MAX_VALUE, true));
    }

    @Test void raid0Capacity() { expectCapacity(RaidLevel.RAID0, 3, 3); }
    @Test void raid1Capacity() { expectCapacity(RaidLevel.RAID1, 3, 1); }
    @Test void raid5Capacity() { expectCapacity(RaidLevel.RAID5, 4, 3); }
    @Test void raid6Capacity() { expectCapacity(RaidLevel.RAID6, 5, 3); }
    @Test void raid10Capacity() { expectCapacity(RaidLevel.RAID10, 6, 3); }

    @Test void smallestMemberSetsCapacity() {
        List<UUID> ids = List.of(rig.loose(SSD).id(), rig.loose(HDD).id(), rig.loose(SSD).id());
        assertEquals(2 * ONE, rig.vault.createArray(UUID.randomUUID(), RaidLevel.RAID5, rig.nas, ids).capacityKb());
    }

    @Test void minimumDriveCounts() {
        assertThrows(IllegalArgumentException.class, () -> rig.array(RaidLevel.RAID0, 1));
        assertThrows(IllegalArgumentException.class, () -> rig.array(RaidLevel.RAID1, 1));
        assertThrows(IllegalArgumentException.class, () -> rig.array(RaidLevel.RAID5, 2));
        assertThrows(IllegalArgumentException.class, () -> rig.array(RaidLevel.RAID6, 3));
        assertThrows(IllegalArgumentException.class, () -> rig.array(RaidLevel.RAID10, 2));
        assertThrows(IllegalArgumentException.class, () -> rig.array(RaidLevel.RAID10, 5));
    }

    @Test void aDriveWithItemsCannotBecomeAMember() {
        Drive full = rig.drive(HDD);
        full.insert(STONE, 5, true);
        List<UUID> ids = List.of(full.id(), rig.loose(HDD).id());
        assertThrows(IllegalArgumentException.class,
                () -> rig.vault.createArray(UUID.randomUUID(), RaidLevel.RAID1, rig.nas, ids));
        assertEquals(5, full.count(STONE));
    }

    @Test void theSameDriveCannotFillTwoSlots() {
        UUID id = rig.loose(HDD).id();
        assertThrows(IllegalArgumentException.class,
                () -> rig.vault.createArray(UUID.randomUUID(), RaidLevel.RAID1, rig.nas, List.of(id, id)));
    }

    /** Fails the given slots in turn and checks that only the last failure takes the array offline. */
    private void expectSurvival(RaidLevel level, int drives, int... failures) {
        Rig r = new Rig();
        RaidArray a = r.array(level, drives);
        a.insert(STONE, 100, true);
        assertEquals(RaidArray.State.HEALTHY, a.state());
        for (int i = 0; i < failures.length; i++) {
            fail(r, a, failures[i]);
            boolean last = i == failures.length - 1;
            assertEquals(last ? RaidArray.State.OFFLINE : RaidArray.State.DEGRADED, a.state(), "after failure " + (i + 1));
            assertEquals(last ? 0 : 100, a.count(STONE));
        }
    }

    @Test void raid0Survival() { expectSurvival(RaidLevel.RAID0, 3, 1); }
    @Test void raid1Survival() { expectSurvival(RaidLevel.RAID1, 3, 0, 1, 2); }
    @Test void raid5Survival() { expectSurvival(RaidLevel.RAID5, 4, 3, 0); }
    @Test void raid6Survival() { expectSurvival(RaidLevel.RAID6, 5, 0, 2, 4); }

    @Test void raid10Survival() {
        expectSurvival(RaidLevel.RAID10, 6, 0, 2, 4, 1);
        expectSurvival(RaidLevel.RAID10, 4, 2, 3);
    }

    @Test void secondFailureInRebuildTakesRaid5Offline() {
        RaidArray a = rig.array(RaidLevel.RAID5, 3);
        a.insert(STONE, 100, true);
        fail(rig, a, 0);
        assertTrue(a.replace(0, rig.drive(HDD).id()));
        rig.vault.tick(rig.nas, 10);
        assertEquals(RaidArray.State.REBUILDING, a.state());
        fail(rig, a, 1);
        assertEquals(RaidArray.State.OFFLINE, a.state());
        assertEquals(0, a.extract(STONE, 100, true));
        rig.member(a, 1).repair();
        assertEquals(100, a.count(STONE));
        assertEquals(RaidArray.State.REBUILDING, a.state());
    }

    @Test void rebuildRunsAtDriveSpeed() {
        RaidArray a = rig.array(RaidLevel.RAID1, 2);
        fail(rig, a, 0);
        a.replace(0, rig.drive(HDD).id());
        assertEquals(250, a.rebuildTicksLeft(0));
        rig.vault.tick(rig.nas, 249);
        assertEquals(RaidArray.State.REBUILDING, a.state());
        rig.vault.tick(rig.nas, 1);
        assertEquals(RaidArray.State.HEALTHY, a.state());
    }

    @Test void rebuildStressesRaid5Members() {
        DriveSpec spec = new DriveSpec("s", 4_000_000, 16, 100_000, Wear.WRITES, false);
        RaidArray five = rig.array(RaidLevel.RAID5, 3, spec);
        RaidArray one = rig.array(RaidLevel.RAID1, 2, spec);
        fail(rig, five, 0);
        fail(rig, one, 0);
        five.replace(0, rig.drive(spec).id());
        one.replace(0, rig.drive(spec).id());
        rig.vault.tick(rig.nas, 1_000);
        assertEquals(1 - 4_000 / 100_000.0, rig.member(five, 1).health(), 1e-9);
        assertEquals(1.0, rig.member(one, 1).health(), 1e-9);
    }

    @Test void hotSpareStartsRebuild() {
        RaidArray a = rig.array(RaidLevel.RAID5, 3);
        Drive spare = rig.drive(HDD);
        assertTrue(a.addSpare(spare.id()));
        assertEquals(1, rig.vault.stores(rig.nas).size(), "a spare is not storage");
        assertEquals(0, spare.insert(STONE, 1, true));
        fail(rig, a, 2);
        assertEquals(spare.id(), a.driveAt(2));
        assertEquals(RaidArray.State.REBUILDING, a.state());
        assertTrue(a.spares().isEmpty());
        rig.vault.tick(rig.nas, 10_000);
        assertEquals(RaidArray.State.HEALTHY, a.state());
    }

    @Test void pullingADriveDoesNotUseUpTheSpare() {
        RaidArray a = rig.array(RaidLevel.RAID5, 3);
        Drive spare = rig.drive(HDD);
        a.addSpare(spare.id());
        UUID pulled = a.driveAt(0);
        rig.vault.unmount(rig.nas, pulled);
        assertEquals(List.of(spare.id()), a.spares());
        rig.vault.mount(rig.nas, pulled);
        assertEquals(RaidArray.State.HEALTHY, a.state());
    }

    @Test void splitArrayIsReachableOnce() {
        RaidArray a = rig.array(RaidLevel.RAID1, 2);
        a.insert(DIAMOND, 10, true);
        Store here = rig.vault.stores(rig.nas).get(0);
        UUID second = a.driveAt(1);
        rig.vault.unmount(rig.nas, second);
        assertTrue(rig.vault.mount(rig.other, second));
        assertTrue(rig.vault.stores(rig.other).isEmpty());
        assertEquals(10, here.count(DIAMOND));

        rig.vault.unmount(rig.nas, a.driveAt(0));
        assertEquals(10, rig.reachable(rig.other).get(DIAMOND));
        assertEquals(0, here.extract(DIAMOND, 10, true), "the old host must lose access with the claim");
        rig.vault.mount(rig.nas, a.driveAt(0));
        assertTrue(rig.vault.stores(rig.nas).isEmpty());
        assertEquals(0, here.extract(DIAMOND, 10, true));
    }

    @Test void staleMemberIsRefused() {
        RaidArray a = rig.array(RaidLevel.RAID1, 2);
        a.insert(DIAMOND, 10, true);
        UUID old = a.driveAt(0);
        long generation = a.generation();
        rig.vault.unmount(rig.nas, old);
        a.replace(0, rig.drive(HDD).id());
        assertTrue(a.generation() > generation);

        rig.vault.unmount(rig.nas, a.driveAt(0));
        rig.vault.unmount(rig.nas, a.driveAt(1));
        rig.vault.mount(rig.other, old);
        assertEquals(RaidArray.State.OFFLINE, a.state());
        assertTrue(rig.reachable(rig.other).isEmpty());
        assertTrue(rig.vault.drive(old).stale());
    }

    @Test void anOfflineArrayTakesNoReplacements() {
        RaidArray a = rig.array(RaidLevel.RAID5, 3);
        a.insert(DIAMOND, 10, true);
        a.addSpare(rig.drive(HDD).id());
        UUID first = a.driveAt(0), second = a.driveAt(1);
        rig.vault.unmount(rig.nas, first);
        rig.vault.unmount(rig.nas, second);
        assertFalse(a.replace(0, rig.drive(HDD).id()));
        rig.vault.drive(a.driveAt(2)).fail();
        assertEquals(second, a.driveAt(1));
        assertEquals(1, a.spares().size());
    }

    @Test void aHealthyDriveInItsBayIsNotReplaced() {
        RaidArray a = rig.array(RaidLevel.RAID1, 2);
        assertFalse(a.replace(0, rig.drive(HDD).id()));
    }

    @Test void aSmallerDriveCannotReplaceABiggerOne() {
        RaidArray a = rig.array(RaidLevel.RAID1, 2, SSD);
        fail(rig, a, 0);
        assertFalse(a.replace(0, rig.drive(HDD).id()));
    }

    @Test void recoverableNeverLosesItems() {
        for (RaidLevel level : RaidLevel.values()) {
            Rig r = new Rig();
            RaidArray a = r.array(level, 4);
            a.insert(STONE, 100, true);
            a.insert(BOW, 7, true);
            Random random = new Random(level.ordinal());
            for (int step = 0; step < 300; step++) {
                int slot = random.nextInt(4);
                Drive d = r.member(a, slot);
                switch (random.nextInt(5)) {
                    case 0 -> d.fail();
                    case 1 -> d.repair();
                    case 2 -> r.vault.unmount(r.nas, d.id());
                    case 3 -> r.vault.mount(r.nas, d.id());
                    default -> a.replace(slot, r.drive(HDD).id());
                }
                assertEquals(100, r.everywhere().get(STONE));
                assertEquals(7, r.everywhere().get(BOW));
            }
            for (int slot = 0; slot < 4; slot++) {
                r.member(a, slot).repair();
                r.vault.mount(r.nas, a.driveAt(slot));
            }
            r.vault.tick(r.nas, 1_000_000);
            assertEquals(RaidArray.State.HEALTHY, a.state(), level.name());
            assertEquals(100, a.count(STONE));
            assertEquals(7, a.count(BOW));
        }
    }

    @Test void permanentLossGivesHalfBackOnce() {
        Rig r = new Rig(FailureMode.PERMANENT);
        RaidArray a = r.array(RaidLevel.RAID5, 3);
        a.insert(STONE, 101, true);
        a.insert(BOW, 1, true);
        Drive first = r.member(a, 0), second = r.member(a, 1);
        first.fail();
        assertNull(first.wreck());
        second.fail();
        assertNull(r.vault.array(a.id()));
        assertEquals(first.wreck(), second.wreck());
        Wreck wreck = r.vault.wreck(first.wreck());
        assertEquals(Map.of(STONE, 50L), wreck.salvageOffer());
        assertEquals(50, wreck.collect(STONE, 1_000, true));
        assertEquals(0, wreck.collect(STONE, 1_000, true));
        assertTrue(wreck.salvageOffer().isEmpty());
        assertEquals(0, wreck.collect(BOW, 1, true));
    }

    @Test void permanentModeKeepsAnArrayThatOnlyHasDrivesPulled() {
        Rig r = new Rig(FailureMode.PERMANENT);
        RaidArray a = r.array(RaidLevel.RAID5, 3);
        a.insert(STONE, 100, true);
        r.vault.unmount(r.nas, a.driveAt(0));
        r.vault.unmount(r.nas, a.driveAt(1));
        assertEquals(RaidArray.State.OFFLINE, a.state());
        r.vault.mount(r.nas, a.driveAt(0));
        r.vault.mount(r.nas, a.driveAt(1));
        assertEquals(100, a.count(STONE));
    }

    @Test void onlyAnEmptyArrayCanBeDissolved() {
        RaidArray a = rig.array(RaidLevel.RAID1, 2);
        a.insert(STONE, 1, true);
        assertFalse(rig.vault.dissolve(a.id()));
        a.extract(STONE, 1, true);
        UUID member = a.driveAt(0);
        assertTrue(rig.vault.dissolve(a.id()));
        assertNull(rig.vault.array(a.id()));
        assertEquals(1, rig.vault.drive(member).insert(STONE, 1, true));
    }

    @Test void onlyAnOfflineArrayCanBeWrittenOff() {
        RaidArray a = rig.array(RaidLevel.RAID0, 2);
        a.insert(STONE, 10, true);
        assertFalse(rig.vault.writeOff(a.id()));
        fail(rig, a, 0);
        assertTrue(rig.vault.writeOff(a.id()));
        assertNull(rig.vault.array(a.id()));
        assertEquals(10, rig.everywhere().get(STONE));
    }
}
