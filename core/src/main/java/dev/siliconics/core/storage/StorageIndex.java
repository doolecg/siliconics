package dev.siliconics.core.storage;

import dev.siliconics.core.ResKey;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/** A network's running count of everything it can reach, so that nothing ever has to scan the drives. */
public final class StorageIndex {
    /** Changed keys with their counts now; 0 means the key has gone. */
    public record Changes(Map<ResKey, Long> counts) {}

    private final Map<ResKey, Long> counts = new HashMap<>();
    private final Set<ResKey> changed = new LinkedHashSet<>();
    private final Predicate<ResKey> marks;
    private final Set<ResKey> marked = new LinkedHashSet<>();
    private long markedRevision, revision;
    private List<ResKey> ordered;

    public StorageIndex() { this(key -> false); }

    /** @param marks keys to keep a list of, so that they can be found without reading everything */
    public StorageIndex(Predicate<ResKey> marks) { this.marks = marks; }

    /** The held keys that were asked for. */
    public Set<ResKey> marked() { return marked; }
    /** Goes up whenever {@link #marked} changes. */
    public long markedRevision() { return markedRevision; }

    /** Goes up whenever any count changes. */
    public long revision() { return revision; }

    public long count(ResKey k) { return counts.getOrDefault(k, 0L); }

    public int types() { return counts.size(); }

    /** Everything held, for filling a terminal as it opens. */
    public void each(BiConsumer<ResKey, Long> seen) { counts.forEach(seen); }

    /** Reads just the requested rows in key order, sharing the ordering while the set of keys stays the same. */
    public void page(Predicate<ResKey> filter, int offset, int limit, BiConsumer<ResKey, Long> seen) {
        if (ordered == null) ordered = counts.keySet().stream().sorted().toList();
        ordered.stream().filter(filter).skip(offset).limit(limit).forEach(k -> seen.accept(k, counts.get(k)));
    }

    public void apply(ResKey k, long delta) {
        if (delta == 0) return;
        long next = Math.addExact(count(k), delta);
        if (next < 0) throw new IllegalStateException("Index of " + k + " would fall to " + next);
        if (next == 0) counts.remove(k);
        else counts.put(k, next);
        if (next == 0 || next == delta) ordered = null;
        changed.add(k);
        revision++;
        if ((next == 0 || next == delta) && marks.test(k)) {
            if (next == 0) marked.remove(k);
            else marked.add(k);
            markedRevision++;
        }
    }

    /** What changed since the last call. */
    public Changes drain() {
        Map<ResKey, Long> out = new LinkedHashMap<>();
        for (ResKey k : changed) out.put(k, count(k));
        changed.clear();
        return new Changes(out);
    }
}
