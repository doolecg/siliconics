package dev.siliconics.core.storage;

import dev.siliconics.core.ResKey;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A backup: how much of each thing the network's hosts could reach when it was taken. It is a list, not a
 * store of items, and restoring from it never makes any. The public constructor and accessors are its
 * saved form.
 *
 * <p>{@link Vault#restore} moves items out of wrecks, up to what this list says is missing. Items reach a
 * wreck only by moving there when a drive or array is destroyed. Whatever a player took out on purpose,
 * carried off to another network on a drive, or still has on a failed drive or offline array is not in a
 * wreck. So no sequence of inserting, extracting, snapshots, failures, repairs and restores can raise the
 * total of any type above what was put in less what was taken out.
 *
 * <p>"Missing" is what the list holds less what the restoring hosts can reach now. No separate tally of
 * items taken out is needed, because taken items are never in a wreck.
 */
public final class Snapshot {
    private final Map<ResKey, Long> counts;
    private final Set<UUID> hosts;

    public Snapshot(Map<ResKey, Long> counts, Set<UUID> hosts) {
        this.counts = Map.copyOf(counts);
        this.hosts = Set.copyOf(hosts);
    }

    public Map<ResKey, Long> counts() { return counts; }

    /** The hosts it was taken from. Losses that happened on these can be restored from it. */
    public Set<UUID> hosts() { return hosts; }

    /** The space the backup takes on its target, in KB. */
    public long sizeKb() {
        long total = 0;
        for (var e : counts.entrySet()) {
            long unit = e.getKey().unitKb();
            long kb = e.getValue() > Long.MAX_VALUE / unit ? Long.MAX_VALUE : e.getValue() * unit;
            total = total > Long.MAX_VALUE - kb ? Long.MAX_VALUE : total + kb;
        }
        return total;
    }

    /** What the list has that {@code held} does not. */
    public Map<ResKey, Long> missing(Map<ResKey, Long> held) {
        Map<ResKey, Long> out = new LinkedHashMap<>();
        counts.forEach((k, n) -> {
            long gap = n - held.getOrDefault(k, 0L);
            if (gap > 0) out.put(k, gap);
        });
        return out;
    }
}
