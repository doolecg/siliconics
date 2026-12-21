package dev.siliconics.automation;

import dev.siliconics.core.ResKey;
import dev.siliconics.core.storage.Store;
import dev.siliconics.network.Network;
import dev.siliconics.platform.ResourcePort;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** A block that a card makes part of network storage. It remembers what the network was told, to report later changes. */
final class PlateStore implements Store {
    private static @Nullable Level closedLevel;
    private static @Nullable BlockPos closedAt;

    private final PortPlate plate;
    private final Supplier<@Nullable ResourcePort> port;
    private final long opsPerTick;
    private @Nullable Map<ResKey, Long> known;

    PlateStore(PortPlate plate, Supplier<@Nullable ResourcePort> port, long opsPerTick) {
        this.plate = plate;
        this.port = port;
        this.opsPerTick = opsPerTick;
    }

    /** Runs a move out of or into the block of a plate while that block is closed to storage, so it cannot move into itself. */
    static long closed(PortPlate plate, LongSupplier move) {
        closedLevel = plate.level();
        closedAt = plate.target();
        try {
            return move.getAsLong();
        } finally {
            closedLevel = null;
            closedAt = null;
        }
    }

    private @Nullable ResourcePort open() {
        return closedAt != null && plate.cable.getLevel() == closedLevel && plate.target().equals(closedAt) ? null : port.get();
    }

    @Override public long insert(ResKey key, long amount, boolean commit) {
        ResourcePort to = open();
        long n = to == null ? 0 : to.insert(key, amount, commit);
        if (commit && n > 0 && known != null) known.merge(key, n, Long::sum);
        return n;
    }

    @Override public long extract(ResKey key, long amount, boolean commit) {
        ResourcePort from = open();
        long n = from == null ? 0 : from.extract(key, amount, commit);
        if (commit && n > 0 && known != null) known.merge(key, -n, (had, change) -> had + change <= 0 ? null : had + change);
        return n;
    }

    /** From what the network was told, which is what its index counts, so that asking every block of a network does not search its slots. */
    @Override public long count(ResKey key) {
        if (known != null) return known.getOrDefault(key, 0L);
        ResourcePort at = port.get();
        return at == null ? 0 : at.count(key);
    }

    private Map<ResKey, Long> scan() {
        Map<ResKey, Long> out = new HashMap<>();
        ResourcePort at = port.get();
        if (at != null) at.each((key, n) -> out.merge(key, n, Long::sum));
        return out;
    }

    /** Tells the network what changed without it. Returns true if anything did. */
    boolean rescan(Network network) {
        if (known == null) return false;
        Map<ResKey, Long> now = scan();
        Set<ResKey> keys = new HashSet<>(known.keySet());
        keys.addAll(now.keySet());
        boolean changed = false;
        for (ResKey key : keys) {
            long delta = now.getOrDefault(key, 0L) - known.getOrDefault(key, 0L);
            network.stored(key, delta);
            changed |= delta != 0;
        }
        known = now;
        return changed;
    }

    @Override public void each(BiConsumer<ResKey, Long> seen) {
        if (known == null) known = scan();
        known.forEach(seen);
    }

    @Override public long usedKb() {
        long[] kb = {0};
        each((key, n) -> kb[0] += n * key.unitKb());
        return kb[0];
    }
    /** A block does not say how much room it has, so it counts as full of what it holds. */
    @Override public long capacityKb() { return usedKb(); }
    @Override public long opsPerTick() { return opsPerTick; }
    @Override public boolean online() { return port.get() != null; }
}
