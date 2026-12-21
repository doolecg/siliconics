package dev.siliconics.core.storage;

import static org.junit.jupiter.api.Assertions.*;

import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RandomMovesTest {
    private static final int MOVES = 100_000, BATCH = 500;
    /** Lasts for the whole test. The smaller drives wear out and are repaired. */
    private static final DriveSpec LASTING = new DriveSpec("lasting", 400_000_000, 640, 0, Wear.NONE, false);

    /** Moves between a player and four machines, with drives pulled, failed, replaced and put elsewhere, and the world saved and loaded. */
    @Test void totalsNeverChange() {
        Random random = new Random(26_4_1);
        Vault vault = new Vault(Rig.settings(FailureMode.RECOVERABLE));
        List<UUID> hosts = new ArrayList<>(), loose = new ArrayList<>();
        for (int i = 0; i < 4; i++) hosts.add(new UUID(1, i));
        for (int i = 0; i < 8; i++) {
            UUID id = new UUID(2, i);
            vault.create(id, i % 4 == 3 ? Rig.HDD : i % 4 == 2 ? Rig.SSD : LASTING);
            vault.mount(hosts.get(i % 4), id);
            loose.add(id);
        }
        int made = 0;
        for (RaidLevel level : List.of(RaidLevel.RAID1, RaidLevel.RAID5, RaidLevel.RAID6, RaidLevel.RAID10)) {
            List<UUID> members = new ArrayList<>();
            for (int i = 0; i < 4; i++) members.add(vault.create(new UUID(3, made * 10 + i), LASTING).id());
            vault.createArray(new UUID(4, made), level, hosts.get(made++), members);
        }
        List<ResKey> keys = new ArrayList<>();
        Map<ResKey, Long> outside = new HashMap<>(), all = new HashMap<>();
        for (int i = 0; i < 40; i++) {
            ResKey key = i % 4 == 3 ? ResKey.fluid("test:fluid" + i) : ResKey.item("test:item" + i);
            keys.add(key);
            outside.put(key, 1_000_000L);
            all.put(key, 1_000_000L);
        }
        Map<UUID, StorageIndex> indexes = new HashMap<>();
        for (UUID host : hosts) join(vault, host, indexes);

        int moved = 0, spares = 0;
        for (int i = 0; i < MOVES; i++) {
            ResKey key = keys.get(random.nextInt(keys.size()));
            UUID host = hosts.get(random.nextInt(hosts.size()));
            List<Store> stores = vault.stores(host);
            int what = random.nextInt(1_000);
            if (what < 950 && !stores.isEmpty()) {
                Store store = stores.get(random.nextInt(stores.size()));
                long amount = 1 + random.nextInt(5_000);
                if (random.nextBoolean()) {
                    long in = Math.min(amount, outside.get(key)), offered = store.insert(key, in, false);
                    long done = store.insert(key, in, true);
                    assertEquals(offered, done, "a store took another amount than it offered");
                    outside.merge(key, -done, Long::sum);
                    moved += done > 0 ? 1 : 0;
                } else {
                    long done = store.extract(key, amount, true);
                    assertTrue(done >= 0 && done <= amount);
                    outside.merge(key, done, Long::sum);
                    moved += done > 0 ? 1 : 0;
                }
            } else if (what < 975) {
                // A drive goes from one machine to another, or lies in a chest for a while.
                UUID id = loose.get(random.nextInt(loose.size()));
                Drive d = vault.drive(id);
                if (d.state() == Drive.State.FAILED) d.repair();
                else if (d.host() != null) vault.unmount(d.host(), id);
                else vault.mount(host, id);
            } else if (what < 985) {
                // One member of an array fails and a blank drive takes its place.
                RaidArray a = vault.array(new UUID(4, random.nextInt(made)));
                int slot = random.nextInt(a.slots());
                if (a.state() == RaidArray.State.HEALTHY) {
                    UUID old = a.driveAt(slot);
                    vault.drive(old).fail();
                    UUID blank = vault.create(new UUID(5, spares++), LASTING).id();
                    vault.mount(a.host(), blank);
                    assertTrue(a.replace(slot, blank), "the new drive was refused");
                    vault.destroyDrive(old);
                }
            } else if (what < 998) vault.tick(host, 1 + random.nextInt(2_000));
            else {
                Vault after = Vault.load(vault.save(true), vault.settings());
                vault = after;
                for (UUID h : hosts) join(vault, h, indexes);
            }
            if (i % BATCH == 0) check(vault, hosts, indexes, outside, all, "after " + i + " moves");
        }
        check(vault, hosts, indexes, outside, all, "at the end");
        assertTrue(moved > MOVES / 2, "only " + moved + " moves did anything");
    }

    private static void join(Vault vault, UUID host, Map<UUID, StorageIndex> indexes) {
        StorageIndex index = new StorageIndex();
        indexes.put(host, index);
        vault.join(host, index);
    }

    private static void check(Vault vault, List<UUID> hosts, Map<UUID, StorageIndex> indexes, Map<ResKey, Long> outside, Map<ResKey, Long> all, String when) {
        Map<ResKey, Long> found = new HashMap<>(outside);
        VaultSave save = vault.save(true);
        save.drives().forEach(d -> d.contents().forEach((k, n) -> found.merge(k, n, Long::sum)));
        save.arrays().forEach(a -> a.contents().forEach((k, n) -> found.merge(k, n, Long::sum)));
        save.wrecks().forEach(w -> w.contents().forEach((k, n) -> found.merge(k, n, Long::sum)));
        assertEquals(all, found, when);
        for (UUID host : hosts) {
            Map<ResKey, Long> there = new HashMap<>(), listed = new HashMap<>();
            for (Store s : vault.stores(host)) s.each((k, n) -> there.merge(k, n, Long::sum));
            indexes.get(host).each((k, n) -> { if (n != 0) listed.put(k, n); });
            assertEquals(there, listed, "the index of a machine " + when);
        }
    }
}
