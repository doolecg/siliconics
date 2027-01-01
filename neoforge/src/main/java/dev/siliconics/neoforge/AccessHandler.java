package dev.siliconics.neoforge;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.ResourcePort;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * A {@link Faces.Access} as a loader handler: one slot for each thing on offer and an empty one at the end to put into.
 * What a transaction takes or puts is held, and moves when the outermost transaction commits. Above zero in
 * {@code pending} is put in, below zero taken out; one kind goes only one way in one transaction.
 */
final class AccessHandler<T extends Resource> extends SnapshotJournal<Map<ResKey, Long>> implements ResourceHandler<T> {
    private final Faces.Access access;
    private final Function<T, @Nullable ResKey> toKey;
    private final Function<ResKey, T> toResource;
    private final T none;
    private Map<ResKey, Long> pending = Map.of();
    private List<ResKey> slots = List.of();

    private AccessHandler(Faces.Access access, Function<T, @Nullable ResKey> toKey, Function<ResKey, T> toResource, T none) {
        this.access = access;
        this.toKey = toKey;
        this.toResource = toResource;
        this.none = none;
    }

    static AccessHandler<ItemResource> items(Faces.Access access, RegistryAccess registries) {
        Keys keys = Keys.in(registries);
        return new AccessHandler<>(access, r -> keys.of(r.getItem(), r.getComponentsPatch()), key -> {
            ItemStack stack = keys.stack(key, 1);
            return stack.isEmpty() ? ItemResource.EMPTY : ItemResource.of(stack);
        }, ItemResource.EMPTY);
    }
    static AccessHandler<FluidResource> fluids(Faces.Access access, RegistryAccess registries) {
        Keys keys = Keys.in(registries);
        return new AccessHandler<>(access, r -> keys.of(r.getFluid(), r.getComponentsPatch()), key -> {
            Fluid fluid = Keys.fluid(key);
            DataComponentPatch patch = fluid == null ? null : keys.patch(key);
            return patch == null ? FluidResource.EMPTY : FluidResource.of(fluid, patch);
        }, FluidResource.EMPTY);
    }

    /** The way in for our own plates, if what this was made for has one. */
    static @Nullable ResourcePort port(ResourceHandler<?> handler) { return handler instanceof AccessHandler<?> a ? a.access.port() : null; }

    @Override protected Map<ResKey, Long> createSnapshot() { return pending; }
    @Override protected void revertToSnapshot(Map<ResKey, Long> snapshot) {
        pending.forEach((key, now) -> {
            long then = snapshot.getOrDefault(key, 0L);
            if (now != then) access.hold(key, Math.abs(then) - Math.abs(now), now > 0);
        });
        pending = snapshot;
    }
    @Override protected void onRootCommit(Map<ResKey, Long> original) {
        Map<ResKey, Long> done = pending;
        pending = Map.of();
        done.forEach((key, n) -> access.move(key, Math.abs(n), n > 0));
    }

    /** The list only changes between transactions, so that a pipe finds each thing where it saw it. */
    private List<ResKey> slots() {
        if (pending.isEmpty()) slots = access.offered();
        return slots;
    }
    private @Nullable ResKey at(int index) {
        List<ResKey> now = pending.isEmpty() && slots.isEmpty() ? slots() : slots;
        return index >= 0 && index < now.size() ? now.get(index) : null;
    }

    @Override public int size() { return slots().size() + 1; }
    @Override public T getResource(int index) {
        ResKey key = getAmountAsLong(index) <= 0 ? null : at(index);
        return key == null ? none : toResource.apply(key);
    }
    @Override public long getAmountAsLong(int index) {
        ResKey key = at(index);
        return key == null ? 0 : Math.max(0, access.stored(key) + Math.min(0, pending.getOrDefault(key, 0L)));
    }
    @Override public long getCapacityAsLong(int index, T resource) { return Integer.MAX_VALUE; }
    @Override public boolean isValid(int index, T resource) { return !resource.isEmpty(); }

    @Override public int insert(int index, T resource, int amount, TransactionContext tx) { return change(resource, amount, true, tx); }
    public int insert(T resource, int amount, TransactionContext tx) { return change(resource, amount, true, tx); }
    @Override public int extract(int index, T resource, int amount, TransactionContext tx) {
        ResKey key = at(index);
        return key != null && key.equals(resource.isEmpty() ? null : toKey.apply(resource)) ? change(resource, amount, false, tx) : 0;
    }
    public int extract(T resource, int amount, TransactionContext tx) { return change(resource, amount, false, tx); }

    private int change(T resource, int amount, boolean in, TransactionContext tx) {
        ResKey key = resource.isEmpty() || amount <= 0 ? null : toKey.apply(resource);
        if (key == null) return 0;
        long waiting = pending.getOrDefault(key, 0L);
        if (in ? waiting < 0 : waiting > 0) return 0;
        int n = (int) Math.min(amount, access.can(key, amount, in));
        if (n <= 0) return 0;
        updateSnapshots(tx);
        access.hold(key, n, in);
        pending = new LinkedHashMap<>(pending);
        pending.put(key, waiting + (in ? n : -n));
        return n;
    }
}
