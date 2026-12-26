package dev.siliconics.core.terminal;

import dev.siliconics.core.ResKey;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What one open terminal has been told. Each key is sent once with a short number; after that only the number travels,
 * and only when its count or its craftable mark differs from what was last sent.
 */
public final class Listing {
    /** One change. {@code key} is null when the number has been explained before. A count of 0 that is not craftable removes the entry. */
    public record Line(int id, ResKey key, long count, boolean craftable) {}

    private static final class Row {
        final int id;
        long count, sentCount;
        boolean craftable, sentCraftable, sent;
        Row(int id) { this.id = id; }
    }

    private final Map<ResKey, Row> rows = new HashMap<>();
    private final Map<Integer, ResKey> keys = new HashMap<>();
    private final Set<ResKey> dirty = new LinkedHashSet<>();
    private final Set<ResKey> crafts = new HashSet<>();
    private int next;

    public Listing() {}

    /** A list that replaces an earlier one carries on from its {@link #next}, so an old number never names a new entry. */
    public Listing(int first) { next = first; }

    /** The number the next new entry gets. */
    public int next() { return next; }

    private Row row(ResKey key) {
        return rows.computeIfAbsent(key, k -> {
            keys.put(next, k);
            return new Row(next++);
        });
    }

    /** The amount now stored. */
    public void count(ResKey key, long count) {
        if (count <= 0 && !rows.containsKey(key)) return;
        row(key).count = count;
        dirty.add(key);
    }

    /** Everything that can be crafted now. */
    public void craftable(Set<ResKey> now) {
        for (ResKey key : now) {
            if (crafts.add(key)) {
                row(key).craftable = true;
                dirty.add(key);
            }
        }
        crafts.removeIf(key -> {
            if (now.contains(key)) return false;
            row(key).craftable = false;
            dirty.add(key);
            return true;
        });
    }

    public boolean pending() { return !dirty.isEmpty(); }

    /** The next packet: changes that fit in {@code maxBytes} together, or a single larger one. */
    public List<Line> take(int maxBytes) {
        List<Line> out = new ArrayList<>();
        int size = 0;
        for (var it = dirty.iterator(); it.hasNext();) {
            ResKey key = it.next();
            Row r = rows.get(key);
            boolean gone = r.count <= 0 && !r.craftable;
            if (r.sent ? r.count == r.sentCount && r.craftable == r.sentCraftable : gone) {
                if (gone) forget(key, r);
                it.remove();
                continue;
            }
            Line line = new Line(r.id, r.sent ? null : key, Math.max(0, r.count), r.craftable);
            int bytes = bytes(line);
            if (!out.isEmpty() && size + bytes > maxBytes) break;
            out.add(line);
            size += bytes;
            it.remove();
            r.sent = true;
            r.sentCount = r.count;
            r.sentCraftable = r.craftable;
            if (gone) forget(key, r);
        }
        return out;
    }

    private void forget(ResKey key, Row r) {
        rows.remove(key);
        keys.remove(r.id);
    }

    /** The key a number stands for, or null if that entry is gone. */
    public ResKey key(int id) { return keys.get(id); }

    /** How large a line is on the wire, in bytes, rounded up. */
    public static int bytes(Line line) {
        ResKey key = line.key();
        return 20 + (key == null ? 0 : key.id().getBytes(StandardCharsets.UTF_8).length + key.data().getBytes(StandardCharsets.UTF_8).length);
    }
}
