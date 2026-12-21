package dev.siliconics.core.storage;

import static dev.siliconics.core.storage.Rig.*;
import static org.junit.jupiter.api.Assertions.*;

import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StorageIndexTest {
    @Test void drainGivesOnlyWhatChanged() {
        StorageIndex index = new StorageIndex();
        index.apply(STONE, 10);
        index.apply(DIAMOND, 2);
        assertEquals(Map.of(STONE, 10L, DIAMOND, 2L), index.drain().counts());
        assertTrue(index.drain().counts().isEmpty());
        index.apply(DIAMOND, -2);
        assertEquals(Map.of(DIAMOND, 0L), index.drain().counts());
        assertEquals(1, index.types());
        assertThrows(IllegalStateException.class, () -> index.apply(STONE, -11));
        assertEquals(10, index.count(STONE));
    }

    @Test void markedKeysAreListed() {
        StorageIndex index = new StorageIndex(DIAMOND::equals);
        index.apply(STONE, 4);
        assertEquals(0, index.markedRevision());
        index.apply(DIAMOND, 1);
        index.apply(DIAMOND, 1);
        assertEquals(java.util.Set.of(DIAMOND), index.marked());
        assertEquals(1, index.markedRevision());
        index.apply(DIAMOND, -2);
        assertTrue(index.marked().isEmpty());
        assertEquals(2, index.markedRevision());
    }

    @Test void indexMatchesDrivesAfterRandomMoves() {
        Rig rig = new Rig();
        StorageIndex index = new StorageIndex();
        rig.vault.join(rig.nas, index);
        Drive single = rig.drive(SSD);
        Drive quantum = rig.drive(QUANTUM);
        RaidArray array = rig.array(RaidLevel.RAID5, 3);
        List<UUID> bays = new ArrayList<>(List.of(single.id(), quantum.id()));
        for (int i = 0; i < 3; i++) bays.add(array.driveAt(i));
        ResKey[] keys = {STONE, DIAMOND, BOW, WATER};
        Random random = new Random(7);
        for (int step = 0; step < 5_000; step++) {
            ResKey key = keys[random.nextInt(keys.length)];
            List<Store> stores = rig.vault.stores(rig.nas);
            Store store = stores.isEmpty() ? null : stores.get(random.nextInt(stores.size()));
            UUID bay = bays.get(random.nextInt(bays.size()));
            switch (random.nextInt(9)) {
                case 0, 1, 2 -> { if (store != null) store.insert(key, random.nextInt(200), true); }
                case 3, 4 -> { if (store != null) store.extract(key, random.nextInt(200), true); }
                case 5 -> rig.vault.unmount(rig.nas, bay);
                case 6 -> rig.vault.mount(rig.nas, bay);
                case 7 -> { if (random.nextBoolean()) rig.vault.drive(bay).fail(); else rig.vault.drive(bay).repair(); }
                default -> rig.vault.setCold(rig.nas, random.nextBoolean());
            }
            Map<ResKey, Long> held = rig.reachable(rig.nas);
            for (ResKey k : keys) assertEquals(held.getOrDefault(k, 0L), index.count(k), "step " + step + " " + k);
            assertEquals(held.size(), index.types());
        }
        rig.vault.leave(rig.nas);
        assertEquals(0, index.types());
    }

    @Test void aReplacedDriveStillPluggedInElsewhereIsIndexedThere() {
        Rig rig = new Rig();
        StorageIndex elsewhere = new StorageIndex();
        rig.vault.join(rig.other, elsewhere);
        RaidArray array = rig.array(RaidLevel.RAID1, 2);
        UUID old = array.driveAt(0);
        rig.vault.unmount(rig.nas, old);
        rig.vault.mount(rig.other, old);
        assertTrue(array.replace(0, rig.drive(HDD).id()));
        rig.vault.stores(rig.other).get(0).insert(STONE, 5, true);
        assertEquals(5, elsewhere.count(STONE));
    }

    @Test void destroyedContentsLeaveTheIndex() {
        Rig rig = new Rig(FailureMode.PERMANENT);
        StorageIndex index = new StorageIndex();
        rig.vault.join(rig.nas, index);
        Drive d = rig.drive(HDD);
        d.insert(STONE, 5, true);
        d.fail();
        assertEquals(0, index.count(STONE));
        d.repair();
        assertEquals(0, index.count(STONE));
    }

    @Test void tenThousandTypesAreTracked() {
        StorageIndex index = new StorageIndex();
        Map<ResKey, Long> want = new HashMap<>();
        for (int i = 0; i < 10_000; i++) {
            index.apply(ResKey.item("mod:item" + i), i + 1);
            want.put(ResKey.item("mod:item" + i), i + 1L);
        }
        assertEquals(10_000, index.types());
        assertEquals(want, index.drain().counts());
    }
}
