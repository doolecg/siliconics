package dev.siliconics.automation;

import dev.siliconics.core.ResKey;
import dev.siliconics.core.storage.Store;
import dev.siliconics.network.Network;
import dev.siliconics.platform.ResourcePort;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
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
    /** What this card was last noted as the reader of. */
    private @Nullable Object readSource, readPlace;
    /** The blocks that the controller read leads to, as last noted, and where that controller is. */
    private List<Place> leading = List.of();
    private @Nullable Place leadsFrom;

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

    /** Which card reads each block and each network of another mod, for all cards of one of ours. */
    private static final class Readers {
        final Map<Object, PlateStore> by = new HashMap<>();
        /** The card that reads the controller which leads to a block. */
        final Map<Place, PlateStore> led = new HashMap<>();
    }
    private record Place(GlobalPos at, @Nullable CardKind kind) {}

    /**
     * The block, unless another card of ours reads the same things already: through a link, at another part of it, in the same network,
     * or by way of a controller that leads to it.
     */
    private @Nullable ResourcePort at() {
        ResourcePort now = port.get();
        Network network = now == null ? null : plate.device().network();
        if (network == null) return now;
        Map<Object, PlateStore> readers = network.memo(Readers.class, n -> new Readers()).by;
        Object source = now.source();
        Place place = place();
        if (taken(readers, place) || taken(readers, source) || led(network, place)) return null;
        reads(readers, place, source);
        return now;
    }

    private @Nullable Place place() { return card.seen() instanceof GlobalPos at ? new Place(at, card.kind()) : null; }

    private boolean taken(Map<Object, PlateStore> readers, @Nullable Object what) {
        PlateStore reader = what == null ? null : readers.get(what);
        if (reader == null || reader == this) return false;
        ResourcePort theirs = reader.port.get();
        return theirs != null && (what.equals(theirs.source()) || what.equals(reader.place()));
    }

    /** Whether a card that still offers a controller to this network reaches this block through it. The controller always wins. */
    private boolean led(Network network, @Nullable Place place) {
        PlateStore reader = place == null ? null : network.memo(Readers.class, n -> new Readers()).led.get(place);
        return reader != null && reader != this && reader.card.offers(reader, network, card)
                && reader.port.get() != null && reader.leadsFrom != null && reader.leadsFrom.equals(reader.place());
    }

    /** Notes what the block just read leads to. Only with a look at all it holds, as a controller can have many blocks. */
    private void lead(boolean reading) {
        Network network = plate.device().network();
        if (network == null) return;
        Map<Place, PlateStore> led = network.memo(Readers.class, n -> new Readers()).led;
        for (Place p : leading) led.remove(p, this);
        leading = List.of();
        leadsFrom = reading ? place() : null;
        if (leadsFrom == null) return;
        ServerLevel level = plate.level().getServer().getLevel(leadsFrom.at().dimension());
        if (level == null) return;
        leading = Controllers.leads(level, leadsFrom.at().pos()).stream().filter(p -> !p.equals(leadsFrom.at().pos()))
                .map(p -> new Place(GlobalPos.of(level.dimension(), p), leadsFrom.kind())).toList();
        for (Place p : leading) led.put(p, this);
    }

    private void reads(Map<Object, PlateStore> readers, @Nullable Place place, @Nullable Object source) {
        if (!Objects.equals(source, readSource) && readSource != null) readers.remove(readSource, this);
        if (!Objects.equals(place, readPlace) && readPlace != null) readers.remove(readPlace, this);
        if (place != null) readers.put(place, this);
        if (source != null) readers.put(source, this);
        readPlace = place;
        readSource = source;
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
        lead(at != null);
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
