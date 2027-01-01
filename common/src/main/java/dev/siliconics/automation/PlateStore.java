package dev.siliconics.automation;

import dev.siliconics.core.ResKey;
import dev.siliconics.core.storage.Store;
import dev.siliconics.network.Network;
import dev.siliconics.platform.ResourcePort;
import java.util.HashMap;
import java.util.Map;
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
    /** The network behind the closed block, which another block may lead to as well. */
    private static @Nullable Network closedNetwork;

    private final CardRun card;
    private final PortPlate plate;
    private final Supplier<@Nullable ResourcePort> port;
    private final long opsPerTick;
    private @Nullable Map<ResKey, Long> known;
    /** Whether {@link #known} came from another mod's network, which its block may have left since. */
    private boolean knownForeign;
    /** What was read last, and how it stood then. While neither changes there is nothing new to read. */
    private @Nullable ResourcePort seen;
    private long seenVersion = -1;

    PlateStore(CardRun card, PortPlate plate, Supplier<@Nullable ResourcePort> port, long opsPerTick) {
        this.card = card;
        this.plate = plate;
        this.port = port;
        this.opsPerTick = opsPerTick;
    }

    /** Runs a move out of or into the block of a plate while that block is closed to storage, so it cannot move into itself. */
    static long closed(PortPlate plate, LongSupplier move) {
        closedLevel = plate.level();
        closedAt = plate.target();
        closedNetwork = closedLevel.isLoaded(closedAt) && closedLevel.getBlockEntity(closedAt) instanceof StorageInterface s ? s.network() : null;
        try {
            return move.getAsLong();
        } finally {
            closedLevel = null;
            closedAt = null;
            closedNetwork = null;
        }
    }

    private @Nullable ResourcePort open() {
        return closedAt != null && plate.cable.getLevel() == closedLevel && plate.target().equals(closedAt) || plate.stopped(card) || leadsToClosed() ? null : at();
    }

    private boolean leadsToClosed() {
        return closedNetwork != null && port.get() instanceof ResourcePort to && to.source() instanceof InterfacePort.Behind s && s.network() == closedNetwork.id;
    }

    /** Which card reads each of the networks of other mods, for all cards of one of ours. */
    private static final class Readers { final Map<Object, PlateStore> by = new HashMap<>(); }

    /** The block, unless it leads to a network that another card of ours reads already. */
    private @Nullable ResourcePort at() {
        ResourcePort now = port.get();
        Object source = now == null ? null : now.source();
        Network network = source == null ? null : plate.device().network();
        if (network == null) return now;
        Map<Object, PlateStore> readers = network.memo(Readers.class, n -> new Readers()).by;
        PlateStore reader = readers.get(source);
        if (reader == this) return now;
        ResourcePort theirs = reader == null ? null : reader.port.get();
        if (theirs != null && source.equals(theirs.source())) return null;
        readers.put(source, this);
        return now;
    }

    @Override public long insert(ResKey key, long amount, boolean commit) {
        // Whoever asked is not to blame for a block that throws, so only this card stops.
        try {
            ResourcePort to = open();
            long n = to == null ? 0 : to.insert(key, amount, commit);
            if (commit && n > 0 && known != null) known.merge(key, n, Long::sum);
            return n;
        } catch (RuntimeException | LinkageError e) {
            plate.failed(card, e);
            return 0;
        }
    }

    @Override public long extract(ResKey key, long amount, boolean commit) {
        try {
            ResourcePort from = open();
            // No more than the network was told of, or its count and what is remembered here would part.
            long n = from == null ? 0 : from.extract(key, known == null ? amount : Math.min(amount, count(key)), commit);
            if (commit && n > 0 && known != null) known.merge(key, -n, (had, change) -> had + change <= 0 ? null : had + change);
            return n;
        } catch (RuntimeException | LinkageError e) {
            plate.failed(card, e);
            return 0;
        }
    }

    /** From what the network was told, which is what its index counts, so that asking every block of a network does not search its slots. */
    @Override public long count(ResKey key) {
        if (known != null) return known.getOrDefault(key, 0L);
        ResourcePort at = at();
        return at == null ? 0 : at.count(key);
    }

    private Map<ResKey, Long> scan() {
        Map<ResKey, Long> out = new HashMap<>();
        ResourcePort at = at();
        seen = at;
        seenVersion = at == null ? -1 : at.version();
        if (at != null) at.each((key, n) -> out.merge(key, n, Long::sum));
        knownForeign = at != null && at.foreign();
        return out;
    }

    /** Tells the network what changed without it. Returns true if anything did. */
    boolean rescan(Network network) {
        if (known == null) return false;
        if (seenVersion != -1) {
            ResourcePort at = at();
            if (at != null && at == seen && at.version() == seenVersion) return false;
        }
        Map<ResKey, Long> now = scan();
        Map<ResKey, Long> gone = known;
        known = now;
        boolean[] changed = {false};
        now.forEach((key, n) -> {
            Long was = gone.remove(key);
            long delta = n - (was == null ? 0 : was);
            network.stored(key, delta);
            changed[0] |= delta != 0;
        });
        gone.forEach((key, was) -> network.stored(key, -was));
        return changed[0] || !gone.isEmpty();
    }

    @Override public void each(BiConsumer<ResKey, Long> seen) {
        if (known == null) {
            try {
                known = scan();
            } catch (RuntimeException | LinkageError e) {
                plate.failed(card, e);
                known = new HashMap<>();
            }
        }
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
    @Override public boolean online() { return at() != null; }
    @Override public boolean foreign() { ResourcePort at = port.get(); return knownForeign || at != null && at.foreign(); }
}
