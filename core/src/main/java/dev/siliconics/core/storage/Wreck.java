package dev.siliconics.core.storage;

import dev.siliconics.core.ResKey;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * What a destroyed drive or array held. Nothing here can be reached by a network. Items leave it only by
 * being moved: back by restoring a snapshot, or out through the recovery bench. Both draw on the same
 * pile, so no item comes back twice.
 */
public final class Wreck {
    final Vault vault;
    final UUID id;
    final UUID volume;
    final UUID host;
    final Contents contents = new Contents((k, delta) -> {});
    /** What the recovery bench still owes, or null before the offer is made. */
    Map<ResKey, Long> owed;

    Wreck(Vault vault, UUID id, UUID volume, UUID host) {
        this.vault = vault;
        this.id = id;
        this.volume = volume;
        this.host = host;
    }

    public UUID id() { return id; }

    /** The drive or array that was destroyed. */
    public UUID volume() { return volume; }

    /** The host that last held it, or null. */
    public UUID host() { return host; }

    public long count(ResKey k) { return contents.count(k); }

    public void each(BiConsumer<ResKey, Long> seen) { contents.each(seen); }

    /**
     * The partial return on offer. The share is worked out on the first call, from what is left at that
     * moment and rounded down for each type, and is never worked out again.
     */
    public Map<ResKey, Long> salvageOffer() {
        if (owed == null) {
            double fraction = vault.settings().salvageFraction();
            owed = new LinkedHashMap<>();
            contents.each((k, n) -> {
                long share = Math.min(n, (long) Math.floor(n * fraction));
                if (share > 0) owed.put(k, share);
            });
        }
        Map<ResKey, Long> offer = new LinkedHashMap<>();
        owed.forEach((k, n) -> {
            long there = Math.min(n, contents.count(k));
            if (there > 0) offer.put(k, there);
        });
        return offer;
    }

    /** Takes up to {@code max} of the offer out of storage, for the bench to hand to the player. */
    public long collect(ResKey k, long max, boolean commit) {
        if (owed == null || max <= 0 || vault.wreck(id) != this) return 0;
        long n = Math.min(max, Math.min(owed.getOrDefault(k, 0L), contents.count(k)));
        if (commit && n > 0) {
            long still = owed.get(k) - n;
            if (still == 0) owed.remove(k);
            else owed.put(k, still);
            contents.remove(k, n);
            vault.prune(this);
        }
        return n;
    }
}
