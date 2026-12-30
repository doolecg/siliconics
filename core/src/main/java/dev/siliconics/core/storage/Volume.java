package dev.siliconics.core.storage;

import dev.siliconics.core.ResKey;
import java.util.UUID;
import java.util.function.BiConsumer;

/** What drives and arrays share: contents under one UUID, and keeping a network's index in step with them. */
abstract sealed class Volume implements Store permits Drive, RaidArray {
    final Vault vault;
    final UUID id;
    final Contents contents;
    /** The host that last held this volume, so a later restore knows whose loss it was. */
    UUID lastHost;
    /** The index that currently counts these contents, or null while no network can reach them. */
    private StorageIndex published;

    Volume(Vault vault, UUID id) {
        this.vault = vault;
        this.id = id;
        this.contents = new Contents((k, delta) -> {
            if (published != null) published.apply(k, delta);
            if (vault.journal != null) vault.journal.note(id, k, delta);
        });
    }

    public UUID id() { return id; }

    /** Everything these contents count as, online or not. */
    void held(BiConsumer<ResKey, Long> seen) { contents.each(seen); }

    /** Called after items have been written, so the drives can wear. */
    abstract void written(long kb);

    @Override public long insert(ResKey k, long n, boolean commit) {
        // Drives hold items and fluids. Chemicals only ever go into tanks.
        if (n <= 0 || k.kind() == ResKey.Kind.GAS || !online()) return 0;
        long take = Math.min(n, Math.max(0, capacityKb() - contents.usedKb()) / k.unitKb());
        if (commit && take > 0) {
            contents.add(k, take);
            written(take * k.unitKb());
        }
        return take;
    }

    @Override public long extract(ResKey k, long n, boolean commit) {
        if (n <= 0 || !online()) return 0;
        long take = Math.min(n, contents.count(k));
        if (commit) contents.remove(k, take);
        return take;
    }

    @Override public long count(ResKey k) { return online() ? contents.count(k) : 0; }

    @Override public long usedKb() { return contents.usedKb(); }

    @Override public void each(BiConsumer<ResKey, Long> seen) {
        if (online()) held(seen);
    }

    void publish(StorageIndex to) {
        if (to == published) return;
        if (published != null) {
            StorageIndex from = published;
            held((k, n) -> from.apply(k, -n));
        }
        published = to;
        if (to != null) held(to::apply);
    }
}
