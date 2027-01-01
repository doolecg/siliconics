package dev.siliconics.automation;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.network.Network;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Platform;
import dev.siliconics.platform.ResourcePort;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * Another storage network, of another mod or behind a {@link StorageInterface}, as the cards of a plate see it. It notes who asks,
 * for {@link dev.siliconics.platform.Faces.Access#asking}.
 */
record ForeignPort(PortPlate plate, ResourcePort port) implements ResourcePort {
    private static @Nullable PortPlate asking;

    static boolean asks(@Nullable Network network) { return asking != null && asking.device().network() == network; }
    /** The plate that asks at this moment, or null for a pipe. */
    static @Nullable PortPlate asker() { return asking; }

    static Platform.Neighbour at(PortPlate plate, Platform.Neighbour block) {
        return new Platform.Neighbour() {
            @Override public @Nullable ResourcePort items() { return of(block.items()); }
            @Override public @Nullable ResourcePort fluids() { return of(block.fluids()); }
            @Override public @Nullable EnergyPort energy() { return block.energy(); }
            private @Nullable ResourcePort of(@Nullable ResourcePort port) { return port != null && port.foreign() ? new ForeignPort(plate, port) : port; }
        };
    }

    private <T> T ask(Supplier<T> what) {
        PortPlate before = asking;
        asking = plate;
        try {
            return what.get();
        } finally {
            asking = before;
        }
    }

    @Override public long insert(ResKey key, long amount, boolean commit) { return ask(() -> port.insert(key, amount, commit)); }
    @Override public long extract(ResKey key, long amount, boolean commit) { return ask(() -> port.extract(key, amount, commit)); }
    @Override public void each(BiConsumer<ResKey, Long> seen) { ask(() -> { port.each(seen); return null; }); }
    @Override public long count(ResKey key) { return ask(() -> port.count(key)); }
    @Override public long move(ResourcePort to, Predicate<ResKey> filter, long max) { return ask(() -> port.move(to, filter, max)); }
    @Override public long take(Predicate<ResKey> filter, long max, Sink to) { return ask(() -> port.take(filter, max, to)); }
    @Override public long fill(ResKey key, long max, Source from) { return ask(() -> port.fill(key, max, from)); }
    @Override public boolean fillAll(List<ResourcePort> items, List<ResourcePort> fluids, List<ResAmount> all) { return ask(() -> port.fillAll(items, fluids, all)); }
    @Override public boolean foreign() { return true; }
    @Override public @Nullable Object source() { return port.source(); }
}
