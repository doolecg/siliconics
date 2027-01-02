package dev.siliconics.neoforge;

import dev.siliconics.platform.Faces;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * The handlers a {@link Faces.Proxy} offers. A pipe may keep one for as long as it likes, so each call asks again where the far
 * block is. While that is not loaded or no longer there, the handler holds nothing and takes nothing.
 */
final class StandIn {
    private StandIn() {}

    /** A handler that stands in for another. */
    private interface Lead { Far<?> far(); }

    /** The far handler itself, or what was given if it is the block's own. Plates look through a link, as the block behind it may be one that they know. */
    @SuppressWarnings("unchecked")
    static <H> @Nullable H through(@Nullable H handler) { return handler instanceof Lead l ? (H) l.far().get() : handler; }

    static @Nullable ResourceHandler<ItemResource> items(BlockCapability<ResourceHandler<ItemResource>, @Nullable Direction> what, Faces.Proxy proxy, @Nullable Direction side) {
        return resources(what, proxy, side, ItemResource.EMPTY);
    }

    static @Nullable ResourceHandler<FluidResource> fluids(BlockCapability<ResourceHandler<FluidResource>, @Nullable Direction> what, Faces.Proxy proxy, @Nullable Direction side) {
        return resources(what, proxy, side, FluidResource.EMPTY);
    }

    static @Nullable EnergyHandler energy(BlockCapability<EnergyHandler, @Nullable Direction> what, Faces.Proxy proxy, @Nullable Direction side) {
        Far<EnergyHandler> far = new Far<>(what, proxy, side);
        if (far.get() == null) return null;
        return new EnergyHandler() {
            @Override public long getAmountAsLong() { return far.ask(EnergyHandler::getAmountAsLong, () -> 0L); }
            @Override public long getCapacityAsLong() { return far.ask(EnergyHandler::getCapacityAsLong, () -> 0L); }
            @Override public int insert(int amount, TransactionContext tx) { return far.ask(h -> h.insert(amount, tx), () -> 0); }
            @Override public int extract(int amount, TransactionContext tx) { return far.ask(h -> h.extract(amount, tx), () -> 0); }
        };
    }

    private static <T extends Resource> @Nullable ResourceHandler<T> resources(BlockCapability<ResourceHandler<T>, @Nullable Direction> what, Faces.Proxy proxy, @Nullable Direction side, T none) {
        Far<ResourceHandler<T>> far = new Far<>(what, proxy, side);
        if (far.get() == null) return null;
        class Slots implements ResourceHandler<T>, Lead {
            @Override public Far<?> far() { return far; }
            private <R> R slot(int index, Function<ResourceHandler<T>, R> ask, R otherwise) {
                return far.ask(h -> index < h.size() ? ask.apply(h) : otherwise, () -> otherwise);
            }
            @Override public int size() { return far.ask(ResourceHandler::size, () -> 0); }
            @Override public T getResource(int index) { return slot(index, h -> h.getResource(index), none); }
            @Override public long getAmountAsLong(int index) { return slot(index, h -> h.getAmountAsLong(index), 0L); }
            @Override public long getCapacityAsLong(int index, T resource) { return slot(index, h -> h.getCapacityAsLong(index, resource), 0L); }
            @Override public boolean isValid(int index, T resource) { return slot(index, h -> h.isValid(index, resource), false); }
            @Override public int insert(int index, T resource, int amount, TransactionContext tx) { return slot(index, h -> h.insert(index, resource, amount, tx), 0); }
            @Override public int extract(int index, T resource, int amount, TransactionContext tx) { return slot(index, h -> h.extract(index, resource, amount, tx), 0); }
            // Passed on whole, since some blocks place things better than one slot at a time.
            @Override public int insert(T resource, int amount, TransactionContext tx) { return far.ask(h -> h.insert(resource, amount, tx), () -> 0); }
            @Override public int extract(T resource, int amount, TransactionContext tx) { return far.ask(h -> h.extract(resource, amount, tx), () -> 0); }
        }
        return new Slots();
    }

    /** The far handler, looked up again only when the far block changes. */
    private static final class Far<H> {
        private final BlockCapability<H, @Nullable Direction> what;
        private final Faces.Proxy proxy;
        private final @Nullable Direction side;
        private @Nullable BlockCapabilityCache<H, @Nullable Direction> cache;
        private boolean busy;

        Far(BlockCapability<H, @Nullable Direction> what, Faces.Proxy proxy, @Nullable Direction side) { this.what = what; this.proxy = proxy; this.side = side; }

        @Nullable H get() {
            Faces.Target t = proxy.proxyAt(side);
            if (t == null) return null;
            if (cache == null || cache.level() != t.level() || !cache.pos().equals(t.pos())) cache = BlockCapabilityCache.create(what, t.level(), t.pos(), t.side());
            return cache.getCapability();
        }

        <R> R ask(Function<H, R> question, Supplier<R> otherwise) {
            // The far block may itself read what stands next to it, which could be this link.
            if (busy) return otherwise.get();
            busy = true;
            try {
                H h = get();
                return h == null ? otherwise.get() : question.apply(h);
            } finally {
                busy = false;
            }
        }
    }
}
