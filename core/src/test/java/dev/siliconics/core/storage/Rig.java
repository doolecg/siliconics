package dev.siliconics.core.storage;

import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** A small world for the tests: one vault, two NAS hosts and a few drive types. */
final class Rig {
    static final ResKey STONE = ResKey.item("minecraft:stone");
    static final ResKey DIAMOND = ResKey.item("minecraft:diamond");
    static final ResKey BOW = new ResKey(ResKey.Kind.ITEM, "minecraft:bow", "{power:5}");
    static final ResKey WATER = ResKey.fluid("minecraft:water");

    static final DriveSpec HDD = new DriveSpec("hdd", 4_000_000, 16, 1_000_000, Wear.HOURS, false);
    static final DriveSpec SSD = new DriveSpec("ssd", 64_000_000, 640, 1_000_000_000, Wear.WRITES, false);
    static final DriveSpec QUANTUM = new DriveSpec("quantum", 64_000_000_000L, 6_400, 0, Wear.NONE, true);

    static final DriveSpec SPRING = new DriveSpec("spring", 0, 1_000_000, 0, Wear.NONE, false, WATER);

    final Vault vault;
    final UUID nas = UUID.randomUUID();
    final UUID other = UUID.randomUUID();

    Rig() { this(FailureMode.RECOVERABLE); }

    Rig(FailureMode mode) { vault = new Vault(settings(mode)); }

    /** No endurance spread, so a test knows exactly when a drive wears out. */
    static StorageSettings settings(FailureMode mode) { return new StorageSettings(mode, 0.5, 0.25, 0, 1); }

    Drive loose(DriveSpec spec) { return vault.create(UUID.randomUUID(), spec); }

    Drive in(UUID host, DriveSpec spec) {
        Drive d = loose(spec);
        vault.mount(host, d.id());
        return d;
    }

    Drive drive(DriveSpec spec) { return in(nas, spec); }

    RaidArray array(RaidLevel level, int drives) { return array(level, drives, HDD); }

    RaidArray array(RaidLevel level, int drives, DriveSpec spec) {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < drives; i++) ids.add(loose(spec).id());
        return vault.createArray(UUID.randomUUID(), level, nas, ids);
    }

    Drive member(RaidArray a, int slot) { return vault.drive(a.driveAt(slot)); }

    /** Everything held anywhere, reachable or not, including what sits in wrecks. */
    Map<ResKey, Long> everywhere() {
        Map<ResKey, Long> all = new HashMap<>();
        VaultSave save = vault.save(true);
        save.drives().forEach(d -> d.contents().forEach((k, n) -> all.merge(k, n, Long::sum)));
        save.arrays().forEach(a -> a.contents().forEach((k, n) -> all.merge(k, n, Long::sum)));
        save.wrecks().forEach(w -> w.contents().forEach((k, n) -> all.merge(k, n, Long::sum)));
        return all;
    }

    Map<ResKey, Long> reachable(UUID host) {
        Map<ResKey, Long> all = new HashMap<>();
        for (Store s : vault.stores(host)) s.each((k, n) -> all.merge(k, n, Long::sum));
        return all;
    }
}
