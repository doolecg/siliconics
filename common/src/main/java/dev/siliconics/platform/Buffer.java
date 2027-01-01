package dev.siliconics.platform;

import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A store of energy in a block of this mod. */
public class Buffer implements EnergyPort {
    private final long capacity;
    private final Runnable changed;
    private long stored;

    public Buffer(long capacity, Runnable changed) { this.capacity = capacity; this.changed = changed; }

    @Override public long stored() { return stored; }
    @Override public long capacity() { return capacity; }

    @Override public long insert(long amount, boolean commit) {
        long n = Math.max(0, Math.min(amount, capacity - stored));
        if (commit && n > 0) { stored += n; changed.run(); }
        return n;
    }
    @Override public long extract(long amount, boolean commit) {
        long n = Math.max(0, Math.min(amount, stored));
        if (commit && n > 0) { stored -= n; changed.run(); }
        return n;
    }

    @Override public Runnable undo() {
        long before = stored;
        return () -> { stored = before; changed.run(); };
    }

    /** The same store, but others may only fill it. */
    public EnergyPort intake() {
        return new EnergyPort() {
            @Override public long stored() { return stored; }
            @Override public long capacity() { return capacity; }
            @Override public long insert(long amount, boolean commit) { return Buffer.this.insert(amount, commit); }
            @Override public long extract(long amount, boolean commit) { return 0; }
            @Override public Runnable undo() { return Buffer.this.undo(); }
        };
    }
    /** The same store, but others may only empty it. */
    public EnergyPort outlet() {
        return new EnergyPort() {
            @Override public long stored() { return stored; }
            @Override public long capacity() { return capacity; }
            @Override public long insert(long amount, boolean commit) { return 0; }
            @Override public long extract(long amount, boolean commit) { return Buffer.this.extract(amount, commit); }
            @Override public Runnable undo() { return Buffer.this.undo(); }
        };
    }

    public void save(ValueOutput out) { out.putLong("energy", stored); }
    public void load(ValueInput in) { stored = Math.max(0, Math.min(capacity, in.getLongOr("energy", 0))); }
}
