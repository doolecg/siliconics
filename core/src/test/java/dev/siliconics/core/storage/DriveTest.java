package dev.siliconics.core.storage;

import static dev.siliconics.core.storage.Rig.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class DriveTest {
    private final Rig rig = new Rig();

    @Test void fourGigabytesHoldsFourThousandItems() {
        Drive d = rig.drive(HDD);
        assertEquals(4_000, d.insert(STONE, 5_000, true));
        assertEquals(4_000, d.count(STONE));
        assertEquals(d.capacityKb(), d.usedKb());
    }

    @Test void extraDataCostsEight() {
        Drive d = rig.drive(HDD);
        assertEquals(500, d.insert(BOW, 1_000, true));
        assertEquals(4_000_000, d.usedKb());
    }

    @Test void aBucketCostsAsMuchAsOnePlainItem() {
        Drive d = rig.drive(HDD);
        assertEquals(4_000_000, d.insert(WATER, Long.MAX_VALUE, true));
    }

    @Test void chemicalsStayOut() {
        Store drive = new Rig().drive(Rig.SSD);
        assertEquals(0, drive.insert(dev.siliconics.core.ResKey.gas("mekanism:oxygen"), 1_000, true));
        assertEquals(0, drive.usedKb());
    }

    @Test void fullDriveRefusesRest() {
        Drive d = rig.drive(HDD);
        d.insert(STONE, 3_999, true);
        assertEquals(0, d.insert(BOW, 1, true));
        assertEquals(1, d.insert(DIAMOND, 64, true));
        assertEquals(0, d.insert(STONE, 1, true));
    }

    @Test void simulateChangesNothing() {
        Drive d = rig.drive(SSD);
        d.insert(STONE, 100, true);
        double health = d.health();
        assertEquals(50, d.insert(DIAMOND, 50, false));
        assertEquals(30, d.extract(STONE, 30, false));
        assertEquals(100, d.count(STONE));
        assertEquals(0, d.count(DIAMOND));
        assertEquals(health, d.health());
    }

    @Test void extractGivesOnlyWhatIsThere() {
        Drive d = rig.drive(HDD);
        d.insert(STONE, 10, true);
        assertEquals(10, d.extract(STONE, 64, true));
        assertEquals(0, d.extract(STONE, 64, true));
        assertEquals(0, d.insert(STONE, -5, true));
        assertEquals(0, d.extract(STONE, -5, true));
        assertEquals(0, d.usedKb());
    }

    @Test void hugeAmountsDoNotOverflow() {
        Drive d = rig.drive(new DriveSpec("big", Long.MAX_VALUE, 1, 1, Wear.NONE, false));
        assertEquals(Long.MAX_VALUE / 1_000, d.insert(STONE, Long.MAX_VALUE, true));
        assertEquals(0, d.insert(DIAMOND, Long.MAX_VALUE, true));
        assertTrue(d.usedKb() > 0);
    }

    @Test void endlessDriveNeverRunsOut() {
        Drive d = rig.drive(SPRING);
        StorageIndex index = new StorageIndex();
        rig.vault.join(rig.nas, index);
        assertEquals(Drive.ENDLESS, index.count(WATER));
        for (int i = 0; i < 3; i++) assertEquals(5_000_000_000L, d.extract(WATER, 5_000_000_000L, true));
        assertEquals(700, d.insert(WATER, 700, true));
        assertEquals(Drive.ENDLESS, d.count(WATER));
        assertEquals(Drive.ENDLESS, index.count(WATER));
        assertEquals(0, d.extract(WATER, -5, true));
        assertEquals(0, d.insert(STONE, 64, true));
        assertEquals(0, d.extract(STONE, 64, true));
        rig.vault.unmount(rig.nas, d.id());
        assertEquals(0, index.count(WATER));
        assertEquals(0, d.usedKb());
    }

    @Test void endlessDriveJoinsNoArray() {
        Drive a = rig.drive(SPRING), b = rig.drive(SPRING);
        assertThrows(IllegalArgumentException.class, () -> rig.vault.createArray(UUID.randomUUID(), RaidLevel.RAID1, rig.nas, java.util.List.of(a.id(), b.id())));
    }

    @Test void writesWearASolidStateDrive() {
        Drive d = rig.drive(new DriveSpec("tiny", 64_000_000, 1, 1_000, Wear.WRITES, false));
        d.insert(STONE, 500, true);
        assertEquals(0.5, d.health(), 1e-9);
        d.extract(STONE, 500, true);
        assertEquals(0.5, d.health(), 1e-9);
        d.insert(STONE, 300, true);
        assertEquals(Drive.State.WORN, d.state());
        d.insert(STONE, 200, true);
        assertEquals(Drive.State.FAILED, d.state());
        assertEquals(0.0, d.health());
        assertEquals(0, d.count(STONE));
        assertEquals(0, d.extract(STONE, 1, true));
        assertEquals(0, d.insert(STONE, 1, true));
        d.repair();
        assertEquals(500, d.count(STONE));
        assertEquals(1.0, d.health());
    }

    @Test void poweredHoursWearAHardDisk() {
        Drive d = rig.drive(new DriveSpec("old", 4_000_000, 16, 1, Wear.HOURS, false));
        rig.vault.tick(rig.nas, 36_000);
        assertEquals(0.5, d.health(), 1e-9);
        rig.vault.tick(rig.other, 72_000);
        assertEquals(0.5, d.health(), 1e-9);
        rig.vault.tick(rig.nas, 36_000);
        assertEquals(Drive.State.FAILED, d.state());
    }

    @Test void failureOffNeverFails() {
        Rig off = new Rig(FailureMode.OFF);
        Drive d = off.drive(new DriveSpec("tiny", 64_000_000, 1, 10, Wear.WRITES, false));
        d.insert(STONE, 100, true);
        d.fail();
        assertEquals(100, d.count(STONE));
        off.vault.settings(settings(FailureMode.PERMANENT));
        d.insert(STONE, 1, true);
        assertEquals(101, d.count(STONE), "a drive worn out while failure was off must not destroy items when it is turned on");
    }

    @Test void identicalDrivesDoNotWearOutTogether() {
        Vault vault = new Vault(StorageSettings.DEFAULTS);
        DriveSpec spec = new DriveSpec("tiny", 64_000_000, 1, 1_000, Wear.WRITES, false);
        UUID first = new UUID(1, 1), second = new UUID(2, 9_999);
        Drive a = vault.create(first, spec);
        Drive b = vault.create(second, spec);
        a.insert(STONE, 500, true);
        b.insert(STONE, 500, true);
        assertNotEquals(a.health(), b.health());
    }

    @Test void quantumDriveIsOfflineWhileWarm() {
        Drive d = rig.drive(QUANTUM);
        assertFalse(d.online());
        rig.vault.setCold(rig.nas, true);
        d.insert(STONE, 100, true);
        rig.vault.setCold(rig.nas, false);
        assertEquals(Drive.State.WARM, d.state());
        assertEquals(0, d.extract(STONE, 1, true));
        rig.vault.setCold(rig.nas, true);
        assertEquals(100, d.count(STONE));
    }

    @Test void oneDriveCannotBeInTwoPlaces() {
        Drive d = rig.drive(HDD);
        d.insert(STONE, 10, true);
        assertFalse(rig.vault.mount(rig.other, d.id()));
        assertTrue(rig.vault.mount(rig.nas, d.id()));
        assertEquals(1, rig.vault.stores(rig.nas).size());
        assertTrue(rig.vault.stores(rig.other).isEmpty());
    }

    @Test void oldHandleStopsWorkingWhenTheDriveMoves() {
        Drive d = rig.drive(HDD);
        d.insert(STONE, 10, true);
        Store old = rig.vault.stores(rig.nas).get(0);
        rig.vault.unmount(rig.nas, d.id());
        rig.vault.mount(rig.other, d.id());
        assertEquals(0, old.extract(STONE, 10, true));
        assertEquals(0, old.count(STONE));
        assertEquals(10, rig.vault.stores(rig.other).get(0).extract(STONE, 10, true));
    }

    @Test void creatingAnExistingDriveKeepsItsContents() {
        Drive d = rig.drive(HDD);
        d.insert(STONE, 10, true);
        assertSame(d, rig.vault.create(d.id(), HDD));
        assertEquals(10, d.count(STONE));
    }

    @Test void destroyedDriveLeavesNothingBehindForACopy() {
        Drive d = rig.drive(HDD);
        d.insert(STONE, 10, true);
        rig.vault.destroyDrive(d.id());
        assertFalse(rig.vault.mount(rig.other, d.id()));
        assertEquals(0, rig.vault.create(d.id(), HDD).count(STONE));
        assertEquals(10, rig.everywhere().get(STONE));
    }
}
