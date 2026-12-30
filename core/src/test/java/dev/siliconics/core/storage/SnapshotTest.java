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

class SnapshotTest {
    private final Rig rig = new Rig(FailureMode.PERMANENT);

    @Test void restoreAfterLossReturnsAll() {
        RaidArray a = rig.array(RaidLevel.RAID0, 2);
        a.insert(STONE, 100, true);
        a.insert(BOW, 3, true);
        Snapshot snap = rig.vault.snapshot(List.of(rig.nas));
        rig.member(a, 0).fail();
        assertTrue(rig.reachable(rig.nas).isEmpty());

        rig.drive(SSD);
        assertEquals(Map.of(STONE, 100L, BOW, 3L), rig.vault.restore(snap, List.of(rig.nas)));
        assertEquals(Map.of(STONE, 100L, BOW, 3L), rig.reachable(rig.nas));
        assertTrue(rig.vault.restore(snap, List.of(rig.nas)).isEmpty());
        assertTrue(rig.vault.wrecks().isEmpty());
    }

    @Test void restoreAfterTheNasIsGoneFillsANewOne() {
        Drive d = rig.drive(SSD);
        d.insert(STONE, 100, true);
        Snapshot snap = rig.vault.snapshot(List.of(rig.nas));
        rig.vault.unmountAll(rig.nas);
        rig.vault.destroyDrive(d.id());
        rig.in(rig.other, SSD);
        assertEquals(Map.of(STONE, 100L), rig.vault.restore(snap, List.of(rig.other)));
    }

    @Test void burntArrayIsRestorable() {
        Rig r = new Rig(FailureMode.RECOVERABLE);
        RaidArray a = r.array(RaidLevel.RAID5, 3);
        a.insert(STONE, 100, true);
        Snapshot snap = r.vault.snapshot(List.of(r.nas));
        List<UUID> drives = List.of(a.driveAt(0), a.driveAt(1), a.driveAt(2));
        r.vault.unmountAll(r.nas);
        r.vault.destroyDrive(drives.get(0));
        r.drive(SSD);
        assertTrue(r.vault.restore(snap, List.of(r.nas)).isEmpty(), "two of three drives still hold it all");
        r.vault.destroyDrive(drives.get(1));
        assertEquals(Map.of(STONE, 100L), r.vault.restore(snap, List.of(r.nas)));
        assertEquals(Map.of(STONE, 100L), r.everywhere());
        r.vault.destroyDrive(drives.get(2));
        assertTrue(r.vault.restore(snap, List.of(r.nas)).isEmpty());
    }

    @Test void arrayLostBeforeTheUpdateIsRestorable() {
        Rig r = new Rig(FailureMode.RECOVERABLE);
        RaidArray a = r.array(RaidLevel.RAID1, 2);
        a.insert(STONE, 100, true);
        Snapshot snap = r.vault.snapshot(List.of(r.nas));
        VaultSave save = r.vault.save(true);
        Vault old = Vault.load(new VaultSave(List.of(), save.arrays(), save.wrecks()), Rig.settings(FailureMode.RECOVERABLE));
        old.mount(r.nas, old.create(UUID.randomUUID(), SSD).id());
        assertEquals(Map.of(STONE, 100L), old.restore(snap, List.of(r.nas)));
    }

    @Test void restoreReturnsOnlyWhatIsMissing() {
        Drive doomed = rig.drive(SSD), safe = rig.drive(SSD);
        doomed.insert(STONE, 60, true);
        safe.insert(STONE, 40, true);
        Snapshot snap = rig.vault.snapshot(List.of(rig.nas));
        doomed.fail();
        safe.insert(STONE, 25, true);
        assertEquals(Map.of(STONE, 35L), rig.vault.restore(snap, List.of(rig.nas)));
        assertEquals(100, safe.count(STONE));
    }

    @Test void endlessWaterIsNotBackedUp() {
        rig.drive(SPRING);
        rig.drive(SSD).insert(STONE, 100, true);
        assertEquals(Map.of(STONE, 100L), rig.vault.snapshot(List.of(rig.nas)).counts());
    }

    @Test void itemsTakenOutDoNotComeBack() {
        Drive d = rig.drive(SSD);
        d.insert(DIAMOND, 10, true);
        Snapshot snap = rig.vault.snapshot(List.of(rig.nas));
        d.extract(DIAMOND, 7, true);
        assertTrue(rig.vault.restore(snap, List.of(rig.nas)).isEmpty());
        d.fail();
        rig.drive(SSD);
        assertEquals(Map.of(DIAMOND, 3L), rig.vault.restore(snap, List.of(rig.nas)));
    }

    @Test void movingTheDrivesElsewhereIsNotALoss() {
        Drive d = rig.drive(SSD);
        d.insert(DIAMOND, 10, true);
        Snapshot snap = rig.vault.snapshot(List.of(rig.nas));
        rig.vault.unmount(rig.nas, d.id());
        rig.vault.mount(rig.other, d.id());
        rig.drive(SSD);
        assertTrue(rig.vault.restore(snap, List.of(rig.nas)).isEmpty());
    }

    @Test void anOfflineArrayIsNotRestoredInRecoverableMode() {
        Rig r = new Rig();
        RaidArray a = r.array(RaidLevel.RAID0, 2);
        a.insert(STONE, 100, true);
        Snapshot snap = r.vault.snapshot(List.of(r.nas));
        r.member(a, 0).fail();
        r.drive(SSD);
        assertTrue(r.vault.restore(snap, List.of(r.nas)).isEmpty());
    }

    @Test void aSnapshotDoesNotReachAnotherPlayersWreck() {
        Drive mine = rig.drive(SSD);
        mine.insert(STONE, 1, true);
        Snapshot snap = rig.vault.snapshot(List.of(rig.nas));
        mine.extract(STONE, 1, true);
        Drive theirs = rig.in(rig.other, SSD);
        theirs.insert(STONE, 50, true);
        theirs.fail();
        assertTrue(rig.vault.restore(snap, List.of(rig.nas)).isEmpty());
    }

    @Test void whatDoesNotFitStaysRestorable() {
        Drive big = rig.drive(SSD);
        big.insert(STONE, 5_000, true);
        Snapshot snap = rig.vault.snapshot(List.of(rig.nas));
        big.fail();
        rig.drive(HDD);
        assertEquals(Map.of(STONE, 4_000L), rig.vault.restore(snap, List.of(rig.nas)));
        rig.drive(HDD);
        assertEquals(Map.of(STONE, 1_000L), rig.vault.restorable(snap, List.of(rig.nas)));
        assertEquals(Map.of(STONE, 1_000L), rig.vault.restore(snap, List.of(rig.nas)));
    }

    /**
     * Random play with insert, extract, snapshot, restore, failure, repair, salvage, write-off, new arrays
     * and drives moving between two hosts. Everything held must always equal what was put in less what was
     * taken out, so nothing is ever copied and nothing vanishes.
     */
    @Test void restoreNeverDuplicates() {
        ResKey[] keys = {STONE, DIAMOND, BOW};
        DriveSpec frail = new DriveSpec("frail", 4_000_000, 500, 3_000, Wear.WRITES, false);
        for (int seed = 0; seed < 60; seed++) {
            Random random = new Random(seed);
            Rig r = new Rig(seed % 2 == 0 ? FailureMode.PERMANENT : FailureMode.RECOVERABLE);
            Map<ResKey, Long> net = new HashMap<>();
            List<UUID> drives = new ArrayList<>();
            List<UUID> arrays = new ArrayList<>();
            List<Snapshot> snaps = new ArrayList<>();
            Map<UUID, StorageIndex> indexes = Map.of(r.nas, new StorageIndex(), r.other, new StorageIndex());
            indexes.forEach(r.vault::join);
            for (int i = 0; i < 6; i++) drives.add(r.in(i < 4 ? r.nas : r.other, frail).id());
            RaidArray first = r.array(RaidLevel.RAID5, 3, frail);
            arrays.add(first.id());
            for (int i = 0; i < 3; i++) drives.add(first.driveAt(i));
            for (int step = 0; step < 600; step++) {
                UUID host = random.nextBoolean() ? r.nas : r.other;
                ResKey key = keys[random.nextInt(keys.length)];
                UUID id = drives.get(random.nextInt(drives.size()));
                Drive d = r.vault.drive(id);
                List<Store> stores = r.vault.stores(host);
                Store store = stores.isEmpty() ? null : stores.get(random.nextInt(stores.size()));
                RaidArray a = r.vault.array(arrays.get(random.nextInt(arrays.size())));
                List<Wreck> wrecks = r.vault.wrecks();
                switch (random.nextInt(19)) {
                    case 0, 1, 2 -> { if (store != null) net.merge(key, store.insert(key, random.nextInt(300), true), Long::sum); }
                    case 3 -> { if (store != null) net.merge(key, -store.extract(key, random.nextInt(300), true), Long::sum); }
                    case 4 -> snaps.add(r.vault.snapshot(List.of(host)));
                    case 5, 6 -> { if (!snaps.isEmpty()) r.vault.restore(snaps.get(random.nextInt(snaps.size())), List.of(host)); }
                    case 7 -> { if (d != null) d.fail(); }
                    case 8 -> { if (d != null) d.repair(); }
                    case 9 -> r.vault.unmountAll(host);
                    case 10, 11 -> r.vault.mount(host, id);
                    case 12 -> {
                        if (!wrecks.isEmpty()) {
                            Wreck w = wrecks.get(random.nextInt(wrecks.size()));
                            w.salvageOffer();
                            net.merge(key, -w.collect(key, random.nextInt(300), true), Long::sum);
                        }
                    }
                    case 13 -> { if (a != null) r.vault.writeOff(a.id()); }
                    case 14 -> { if (random.nextInt(10) == 0) r.vault.destroyDrive(id); else drives.add(r.in(host, frail).id()); }
                    case 15, 16 -> {
                        // Half the time a new blank drive in the right host, so replacements and spares happen often.
                        UUID fresh = id;
                        if (a != null && a.host() != null && random.nextBoolean()) {
                            fresh = r.in(a.host(), frail).id();
                            drives.add(fresh);
                        }
                        if (a != null && random.nextInt(4) > 0) a.replace(random.nextInt(a.slots()), fresh);
                        else if (a != null) a.addSpare(fresh);
                    }
                    case 17 -> {
                        List<UUID> pair = List.of(id, drives.get(random.nextInt(drives.size())));
                        UUID made = UUID.randomUUID();
                        try {
                            r.vault.createArray(made, RaidLevel.RAID1, host, pair);
                            arrays.add(made);
                        } catch (IllegalArgumentException refused) {
                            assertNull(r.vault.array(made));
                        }
                    }
                    default -> r.vault.tick(host, random.nextInt(20));
                }
                Map<ResKey, Long> all = r.everywhere();
                for (ResKey k : keys) {
                    long limit = net.getOrDefault(k, 0L);
                    assertEquals(limit, all.getOrDefault(k, 0L), "seed " + seed + " step " + step + " " + k);
                    long seen = r.reachable(r.nas).getOrDefault(k, 0L) + r.reachable(r.other).getOrDefault(k, 0L);
                    assertTrue(seen <= limit, "seed " + seed + " step " + step);
                    for (UUID h : indexes.keySet()) {
                        assertEquals(r.reachable(h).getOrDefault(k, 0L), indexes.get(h).count(k),
                                "index, seed " + seed + " step " + step);
                    }
                }
            }
        }
    }
}
