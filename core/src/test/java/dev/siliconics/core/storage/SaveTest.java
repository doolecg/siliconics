package dev.siliconics.core.storage;

import static dev.siliconics.core.storage.Rig.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SaveTest {
    @Test void saveRoundTrip() {
        Rig rig = new Rig(FailureMode.PERMANENT);
        Drive single = rig.drive(SSD);
        single.insert(BOW, 4, true);
        RaidArray a = rig.array(RaidLevel.RAID6, 4);
        a.insert(STONE, 500, true);
        a.addSpare(rig.drive(HDD).id());
        UUID secondSpare = rig.drive(HDD).id();
        rig.member(a, 1).fail();
        rig.vault.tick(rig.nas, 100);
        a.addSpare(secondSpare);
        Drive dead = rig.drive(SSD);
        dead.insert(DIAMOND, 9, true);
        dead.fail();
        rig.vault.wreck(dead.wreck()).salvageOffer();
        Drive cold = rig.drive(QUANTUM);
        rig.vault.setCold(rig.nas, true);
        cold.insert(WATER, 1_500, true);

        VaultSave saved = rig.vault.save(true);
        Vault loaded = Vault.load(saved, Rig.settings(FailureMode.PERMANENT));
        assertEquals(saved, loaded.save(true));

        RaidArray back = loaded.array(a.id());
        assertEquals(RaidArray.State.REBUILDING, back.state());
        assertEquals(a.rebuildTicksLeft(1), back.rebuildTicksLeft(1));
        assertEquals(List.of(secondSpare), back.spares());
        assertEquals(500, back.count(STONE));
        assertEquals(1_500, loaded.drive(cold.id()).count(WATER));
        assertEquals(4, loaded.wreck(dead.wreck()).collect(DIAMOND, 100, true));
        assertEquals(rig.vault.stores(rig.nas).size(), loaded.stores(rig.nas).size());
    }

    @Test void onlyChangesNeedSaving() {
        Rig rig = new Rig();
        Drive d = rig.drive(SSD);
        d.insert(STONE, 10, true);
        d.insert(DIAMOND, 1, true);
        rig.vault.drainChanged();
        assertTrue(rig.vault.drainChanged().isEmpty());
        d.extract(DIAMOND, 1, true);
        d.insert(STONE, 5, false);
        assertEquals(Map.of(d.id(), Map.of(DIAMOND, 0L)), rig.vault.drainChanged());
    }

    @Test void destroyedDriveForgetsItsSavedContents() {
        Rig rig = new Rig();
        Drive d = rig.drive(SSD);
        d.insert(STONE, 10, true);
        rig.vault.drainChanged();
        rig.vault.destroyDrive(d.id());
        // A copy of the item is fitted, which finds a blank drive under the same id.
        rig.vault.create(d.id(), SSD).insert(DIAMOND, 2, true);
        assertEquals(Map.of(STONE, 0L, DIAMOND, 2L), rig.vault.drainChanged().get(d.id()));
        assertFalse(rig.vault.drainChanged().containsKey(d.id()));
    }

    @Test void headersCarryNoContents() {
        Rig rig = new Rig();
        rig.drive(SSD).insert(STONE, 10, true);
        assertTrue(rig.vault.save(false).drives().get(0).contents().isEmpty());
    }

    @Test void aSnapshotSurvivesSaving() {
        Rig rig = new Rig(FailureMode.PERMANENT);
        Drive d = rig.drive(SSD);
        d.insert(STONE, 10, true);
        Snapshot s = rig.vault.snapshot(List.of(rig.nas));
        Snapshot copy = new Snapshot(s.counts(), s.hosts());
        assertEquals(10_000, copy.sizeKb());
        d.fail();
        rig.drive(SSD);
        assertEquals(Map.of(STONE, 10L), rig.vault.restore(copy, List.of(rig.nas)));
    }
}
