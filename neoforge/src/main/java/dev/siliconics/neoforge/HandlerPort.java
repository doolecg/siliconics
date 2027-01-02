package dev.siliconics.neoforge;

import dev.siliconics.Keys;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.ResourcePort;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

/** Another block's items or fluids, seen as a {@link ResourcePort}. Every real move happens inside one transaction. */
public final class HandlerPort<T extends Resource> implements ResourcePort {
    private final ResourceHandler<T> handler;
    private final Function<T, @Nullable ResKey> toKey;
    private final Function<ResKey, @Nullable T> fromKey;

    /** Blocks of many parts, such as a vault, hand out one handler at each part. */
    private record Same(Object handler) {
        @Override public boolean equals(Object o) { return o instanceof Same s && s.handler == handler; }
        @Override public int hashCode() { return System.identityHashCode(handler); }
    }
    private final Same source;

    private HandlerPort(ResourceHandler<T> handler, Function<T, @Nullable ResKey> toKey, Function<ResKey, @Nullable T> fromKey) {
        this.handler = handler; this.toKey = toKey; this.fromKey = fromKey;
        source = new Same(handler);
    }
    @Override public Object source() { return source; }

    public static HandlerPort<ItemResource> items(ResourceHandler<ItemResource> handler, RegistryAccess registries) {
        Keys keys = Keys.in(registries);
        return new HandlerPort<>(handler, r -> keys.of(r.getItem(), r.getComponentsPatch()), k -> {
            var item = Keys.item(k);
            DataComponentPatch patch = item == null ? null : keys.patch(k);
            return patch == null ? null : ItemResource.of(item, patch);
        });
    }

    public static HandlerPort<FluidResource> fluids(ResourceHandler<FluidResource> handler, RegistryAccess registries) {
        Keys keys = Keys.in(registries);
        return new HandlerPort<>(handler, r -> keys.of(r.getFluid(), r.getComponentsPatch()), k -> {
            var fluid = Keys.fluid(k);
            DataComponentPatch patch = fluid == null ? null : keys.patch(k);
            return patch == null ? null : FluidResource.of(fluid, patch);
        });
    }

    private static int clamp(long n) { return (int) Math.max(0, Math.min(Integer.MAX_VALUE, n)); }

    /** Storage moves reach another block while the transaction of a take or fill is still open. */
    @SuppressWarnings("deprecation")
    private static Transaction nested() { return Transaction.open(Transaction.getCurrentOpenedTransaction()); }

    @Override public boolean fillAll(List<ResourcePort> items, List<ResourcePort> fluids, List<ResAmount> all) {
        // A native storage network has its own batch transfer when the sides include both kinds of port.
        for (List<ResourcePort> ports : List.of(items, fluids)) {
            for (ResourcePort port : ports) if (port.foreign()) return port.fillAll(items, fluids, all);
        }
        try (Transaction tx = nested()) {
            for (ResAmount a : all) {
                long left = a.amount();
                for (ResourcePort to : a.key().kind() == ResKey.Kind.FLUID ? fluids : items) {
                    if (left > 0 && to instanceof HandlerPort<?> into) left -= into.put(a.key(), left, tx);
                }
                if (left > 0) return false;
            }
            tx.commit();
            return true;
        }
    }

    private long put(ResKey key, long amount, Transaction tx) {
        T r = fromKey.apply(key);
        return r == null || r.isEmpty() ? 0 : handler.insert(r, clamp(amount), tx);
    }

    @Override public long insert(ResKey key, long amount, boolean commit) {
        T r = amount > 0 ? fromKey.apply(key) : null;
        if (r == null || r.isEmpty()) return 0;
        try (Transaction tx = nested()) {
            int n = handler.insert(r, clamp(amount), tx);
            if (commit) tx.commit();
            return n;
        }
    }

    @Override public long extract(ResKey key, long amount, boolean commit) {
        T r = amount > 0 ? fromKey.apply(key) : null;
        if (r == null || r.isEmpty()) return 0;
        try (Transaction tx = nested()) {
            int n = handler.extract(r, clamp(amount), tx);
            if (commit) tx.commit();
            return n;
        }
    }

    @Override public void each(BiConsumer<ResKey, Long> seen) {
        for (int i = 0, n = handler.size(); i < n; i++) {
            T r = handler.getResource(i);
            long amount = r.isEmpty() ? 0 : handler.getAmountAsLong(i);
            ResKey key = amount > 0 ? toKey.apply(r) : null;
            if (key != null) seen.accept(key, amount);
        }
    }

    @SuppressWarnings("unchecked")
    @Override public long move(ResourcePort to, Predicate<ResKey> filter, long max) {
        // Two loader handlers of the same kind can share one transaction. Anything else goes through the two-sided path.
        if (!(to instanceof HandlerPort<?> other)) return take(filter, max, to::insert);
        ResourceHandler<T> target = (ResourceHandler<T>) other.handler;
        long moved = 0;
        for (int i = 0; i < handler.size() && moved < max; i++) {
            T r = handler.getResource(i);
            ResKey key = r.isEmpty() ? null : toKey.apply(r);
            if (key == null || other.fromKey.apply(key) == null || !filter.test(key)) continue;
            int want = clamp(max - moved);
            for (int attempt = 0; attempt < 2 && want > 0; attempt++) {
                try (Transaction tx = Transaction.openRoot()) {
                    int out = handler.extract(i, r, want, tx), in = out > 0 ? target.insert(r, out, tx) : 0;
                    if (in == out) { if (out > 0) tx.commit(); moved += out; break; }
                    want = in;
                }
            }
        }
        return moved;
    }

    @Override public long take(Predicate<ResKey> filter, long max, Sink to) {
        long moved = 0;
        for (int i = 0; i < handler.size() && moved < max; i++) {
            T r = handler.getResource(i);
            ResKey key = r.isEmpty() ? null : toKey.apply(r);
            if (key == null || !filter.test(key)) continue;
            int want = clamp(to.offer(key, Math.min(max - moved, handler.getAmountAsLong(i)), false));
            if (want <= 0) continue;
            // Nothing is open while the other side moves, since the storage network of another mod may open a root of its own.
            int out;
            try (Transaction trial = Transaction.openRoot()) { out = handler.extract(i, r, want, trial); }
            // Only what really arrived is taken out, even if the other side takes less than it had said.
            int done = out <= 0 ? 0 : clamp(to.offer(key, out, true));
            if (done <= 0) continue;
            try (Transaction tx = Transaction.openRoot()) {
                handler.extract(i, r, done, tx);
                tx.commit();
                moved += done;
            }
        }
        return moved;
    }

    @Override public long fill(ResKey key, long max, Source from) {
        T r = fromKey.apply(key);
        if (r == null || r.isEmpty()) return 0;
        int have = clamp(from.draw(key, max, false));
        if (have <= 0) return 0;
        int in;
        try (Transaction trial = Transaction.openRoot()) { in = handler.insert(r, have, trial); }
        // Only what was really drawn is put in, even if the other side gives less than it had said.
        int got = in <= 0 ? 0 : clamp(from.draw(key, in, true));
        if (got <= 0) return 0;
        try (Transaction tx = Transaction.openRoot()) {
            handler.insert(r, got, tx);
            tx.commit();
            return got;
        }
    }
}
