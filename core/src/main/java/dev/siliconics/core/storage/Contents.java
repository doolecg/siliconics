package dev.siliconics.core.storage;

import dev.siliconics.core.ResKey;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.ObjLongConsumer;

/**
 * The one copy of what a drive, array or wreck holds. Only this package can change it, so every change
 * goes through the rules of its owner.
 */
public final class Contents {
    private final Map<ResKey, Long> counts = new LinkedHashMap<>();
    private final Set<ResKey> changed = new LinkedHashSet<>();
    private final ObjLongConsumer<ResKey> listener;
    private long usedKb;

    /** {@code listener} hears every change as a key and a signed difference. */
    Contents(ObjLongConsumer<ResKey> listener) {
        this.listener = listener;
    }

    public long count(ResKey k) { return counts.getOrDefault(k, 0L); }

    public int types() { return counts.size(); }

    public long usedKb() { return usedKb; }

    public void each(BiConsumer<ResKey, Long> seen) { counts.forEach(seen); }

    /** A copy of everything, safe to keep. */
    public Map<ResKey, Long> save() { return new LinkedHashMap<>(counts); }

    void add(ResKey k, long n) {
        if (n <= 0) return;
        usedKb = Math.addExact(usedKb, Math.multiplyExact(n, k.unitKb()));
        counts.merge(k, n, Math::addExact);
        changed.add(k);
        listener.accept(k, n);
    }

    void remove(ResKey k, long n) {
        if (n <= 0) return;
        long left = count(k) - n;
        if (left < 0) throw new IllegalStateException("Removing " + n + " of " + k + " but only " + count(k) + " are held");
        if (left == 0) counts.remove(k);
        else counts.put(k, left);
        usedKb -= n * k.unitKb();
        changed.add(k);
        listener.accept(k, -n);
    }

    void moveAllTo(Contents to) {
        save().forEach((k, n) -> {
            to.add(k, n);
            remove(k, n);
        });
    }

    /** Fills an empty Contents from a save, without counting it as a change. */
    void load(Map<ResKey, Long> saved) {
        saved.forEach((k, n) -> {
            counts.put(k, n);
            usedKb = Math.addExact(usedKb, Math.multiplyExact(n.longValue(), k.unitKb()));
        });
    }

    /** Keys changed since the last call, with their counts now; 0 means the key has gone. */
    Map<ResKey, Long> drainChanged() {
        Map<ResKey, Long> out = new LinkedHashMap<>();
        for (ResKey k : changed) out.put(k, count(k));
        changed.clear();
        return out;
    }
}
