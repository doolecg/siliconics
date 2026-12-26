package dev.siliconics.core.terminal;

import dev.siliconics.core.ResKey;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The other end of a {@link Listing}: what the client knows, rebuilt from packets. */
public final class Mirror {
    public record Entry(int id, ResKey key, long count, boolean craftable) {}

    private final Map<Integer, Entry> entries = new LinkedHashMap<>();
    private long version;

    public void apply(List<Listing.Line> lines) {
        for (Listing.Line line : lines) {
            Entry old = entries.get(line.id());
            ResKey key = line.key() != null ? line.key() : old == null ? null : old.key();
            if (key == null) continue;
            if (line.count() <= 0 && !line.craftable()) entries.remove(line.id());
            else entries.put(line.id(), new Entry(line.id(), key, line.count(), line.craftable()));
        }
        version++;
    }

    public void clear() {
        entries.clear();
        version++;
    }

    public Collection<Entry> entries() { return entries.values(); }
    public Entry entry(int id) { return entries.get(id); }
    /** Goes up with every change, so a screen knows when to sort again. */
    public long version() { return version; }
}
