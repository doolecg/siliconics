package dev.siliconics.core;

import java.util.Objects;

/**
 * One kind of thing a network can hold. {@code data} is the canonical text of any extra data, or empty.
 * Amounts are items for ITEM and thousandths of a bucket for FLUID and GAS.
 */
public final class ResKey implements Comparable<ResKey> {
    public enum Kind { ITEM, FLUID, GAS }

    /** Disk figures are in KB so a thousandth of a bucket is a whole number. 1 MB = 1,000 KB. */
    public static final long PLAIN_ITEM_KB = 1_000, DATA_ITEM_KB = 8_000, FLUID_UNIT_KB = 1;

    private final Kind kind;
    private final String id;
    private final String data;
    private final int hash;

    public ResKey(Kind kind, String id, String data) {
        this.kind = Objects.requireNonNull(kind);
        this.id = Objects.requireNonNull(id);
        this.data = Objects.requireNonNull(data);
        this.hash = 31 * (31 * kind.hashCode() + id.hashCode()) + data.hashCode();
    }

    public static ResKey item(String id) { return new ResKey(Kind.ITEM, id, ""); }
    public static ResKey fluid(String id) { return new ResKey(Kind.FLUID, id, ""); }
    /** A chemical of another mod. Only tanks hold these, never drives. */
    public static ResKey gas(String id) { return new ResKey(Kind.GAS, id, ""); }

    public Kind kind() { return kind; }
    public String id() { return id; }
    public String data() { return data; }
    public boolean hasData() { return !data.isEmpty(); }

    /** Disk space used by a single unit. */
    public long unitKb() { return kind != Kind.ITEM ? FLUID_UNIT_KB : hasData() ? DATA_ITEM_KB : PLAIN_ITEM_KB; }

    @Override public boolean equals(Object o) {
        return this == o || o instanceof ResKey k && hash == k.hash && kind == k.kind && id.equals(k.id) && data.equals(k.data);
    }
    @Override public int hashCode() { return hash; }
    @Override public int compareTo(ResKey o) {
        int c = kind.compareTo(o.kind);
        if (c == 0) c = id.compareTo(o.id);
        return c != 0 ? c : data.compareTo(o.data);
    }
    @Override public String toString() { return kind + ":" + id + data; }
}
