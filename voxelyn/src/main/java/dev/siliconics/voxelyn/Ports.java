package dev.siliconics.voxelyn;

import dev.siliconics.Keys;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.ResourcePort;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.voxelyn.api.transfer.EnergyStorage;
import net.voxelyn.api.transfer.FluidStack;
import net.voxelyn.api.transfer.FluidStorage;
import net.voxelyn.api.transfer.ItemKey;
import net.voxelyn.api.transfer.ItemStorage;
import net.voxelyn.api.transfer.Transaction;
import org.jspecify.annotations.Nullable;

/** What other blocks offer, as the shared code sees it. */
final class Ports {
    private Ports() {}

    static int clamp(long n) { return (int) Math.max(0, Math.min(Integer.MAX_VALUE, n)); }

    record Energy(EnergyStorage storage) implements EnergyPort {
        @Override public long stored() { return storage.stored(); }
        @Override public long capacity() { return storage.capacity(); }
        @Override public long insert(long amount, boolean commit) { return amount <= 0 ? 0 : storage.insert(amount, !commit); }
        @Override public long extract(long amount, boolean commit) { return amount <= 0 ? 0 : storage.extract(amount, !commit); }
    }

    /** Blocks of many parts, such as a vault, hand out one storage at each part. */
    private record Same(Object storage) {
        @Override public boolean equals(Object o) { return o instanceof Same s && s.storage == storage; }
        @Override public int hashCode() { return System.identityHashCode(storage); }
    }

    /** Slots or tanks of another block. Each kind of thing moves completely or not at all, even if the other block misbehaves. */
    private abstract static class Slots implements ResourcePort {
        abstract int size();
        abstract @Nullable ResKey key(int slot);
        abstract long amount(int slot);
        abstract long takeFrom(int slot, ResKey key, long amount, boolean commit);
        /** Puts in for a transaction. */
        abstract long put(Transaction all, ResKey key, long amount);

        @Override public void each(BiConsumer<ResKey, Long> seen) {
            for (int i = 0, n = size(); i < n; i++) {
                ResKey key = key(i);
                long amount = key == null ? 0 : amount(i);
                if (amount > 0) seen.accept(key, amount);
            }
        }

        @Override public long move(ResourcePort to, Predicate<ResKey> filter, long max) { return take(filter, max, to::insert); }

        @Override public long take(Predicate<ResKey> filter, long max, Sink to) {
            long moved = 0;
            for (int i = 0; i < size() && moved < max; i++) {
                ResKey key = key(i);
                if (key == null || !filter.test(key)) continue;
                long out = takeFrom(i, key, to.offer(key, Math.min(max - moved, amount(i)), false), false);
                // Only what really arrived is taken out, even if the other side takes less than it had said.
                long done = out <= 0 ? 0 : to.offer(key, out, true);
                if (done > 0) moved += takeFrom(i, key, done, true);
            }
            return moved;
        }

        @Override public long fill(ResKey key, long max, Source from) {
            long in = insert(key, from.draw(key, max, false), false);
            // Only what was really drawn is put in, even if the other side gives less than it had said.
            long got = in <= 0 ? 0 : from.draw(key, in, true);
            return got <= 0 ? 0 : insert(key, got, true);
        }

        @Override public boolean fillAll(List<ResourcePort> items, List<ResourcePort> fluids, List<ResAmount> all) {
            for (List<ResourcePort> ports : List.of(items, fluids)) {
                for (ResourcePort port : ports) if (port.foreign()) return port.fillAll(items, fluids, all);
            }
            try (Transaction together = Transaction.open()) {
                for (ResAmount a : all) {
                    long left = a.amount();
                    for (ResourcePort to : a.key().kind() == ResKey.Kind.FLUID ? fluids : items) {
                        if (left > 0 && to instanceof Slots into) left -= into.put(together, a.key(), left);
                    }
                    if (left > 0) return false;
                }
                together.commit();
                return true;
            }
        }
    }

    static final class Items extends Slots {
        private final ItemStorage storage;
        private final Keys keys;

        private final Same source;

        Items(ItemStorage storage, RegistryAccess registries) { this.storage = storage; keys = Keys.in(registries); source = new Same(storage); }
        @Override public Object source() { return source; }

        @Override int size() { return storage.size(); }
        @Override @Nullable ResKey key(int slot) { return keys.of(storage.get(slot)); }
        @Override long amount(int slot) { return storage.get(slot).getCount(); }
        @Override long takeFrom(int slot, ResKey key, long amount, boolean commit) {
            return amount <= 0 ? 0 : storage.extract(slot, clamp(amount), !commit).getCount();
        }
        @Override long put(Transaction all, ResKey key, long amount) {
            ItemKey item = item(key);
            return item == null ? 0 : all.insert(storage, item, amount);
        }
        // By kind and not by slot, which a storage with very many slots answers faster.
        private @Nullable ItemKey item(ResKey key) {
            ItemStack stack = keys.stack(key, 1);
            return stack.isEmpty() ? null : ItemKey.of(stack);
        }
        @Override public long insert(ResKey key, long amount, boolean commit) {
            ItemKey item = amount <= 0 ? null : item(key);
            return item == null ? 0 : storage.insert(item, amount, !commit);
        }
        @Override public long extract(ResKey key, long amount, boolean commit) {
            ItemKey item = amount <= 0 ? null : item(key);
            return item == null ? 0 : storage.extract(item, amount, !commit);
        }
        @Override public long count(ResKey key) {
            ItemKey item = item(key);
            return item == null ? 0 : storage.amount(item);
        }
        @Override public long version() { return storage.version(); }
    }

    static final class Fluids extends Slots {
        private final FluidStorage storage;
        private final Keys keys;

        private final Same source;

        Fluids(FluidStorage storage, RegistryAccess registries) { this.storage = storage; keys = Keys.in(registries); source = new Same(storage); }
        @Override public Object source() { return source; }

        private FluidStack fluid(ResKey key, long amount) { return Stores.fluid(keys, key, amount); }

        @Override int size() { return storage.tanks(); }
        @Override @Nullable ResKey key(int slot) { return Stores.key(keys, storage.get(slot)); }
        @Override long amount(int slot) { return storage.get(slot).amount(); }
        @Override long takeFrom(int slot, ResKey key, long amount, boolean commit) { return extract(key, amount, commit); }
        @Override long put(Transaction all, ResKey key, long amount) {
            FluidStack fluid = fluid(key, amount);
            return fluid.isEmpty() ? 0 : all.fill(storage, fluid);
        }
        @Override public long insert(ResKey key, long amount, boolean commit) {
            FluidStack fluid = fluid(key, amount);
            return fluid.isEmpty() ? 0 : storage.fill(fluid, !commit);
        }
        @Override public long extract(ResKey key, long amount, boolean commit) {
            FluidStack fluid = fluid(key, amount);
            return fluid.isEmpty() ? 0 : storage.drain(fluid, !commit).amount();
        }
        @Override public long version() { return storage.version(); }
    }
}
