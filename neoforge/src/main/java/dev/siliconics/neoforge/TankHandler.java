package dev.siliconics.neoforge;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Faces;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/** A {@link Faces.Tank} as a loader handler with one slot. Changes wait in {@code pending} until the outermost transaction commits. */
final class TankHandler extends SnapshotJournal<TankHandler.Pending> implements ResourceHandler<FluidResource> {
    /** What came in, or went out if it is below zero. The key is null only while nothing did. */
    record Pending(@Nullable ResKey key, long amount) {}
    private static final Pending NONE = new Pending(null, 0);

    private final Faces.Tank tank;
    private final Keys keys;
    private Pending pending = NONE;

    TankHandler(Faces.Tank tank, RegistryAccess registries) { this.tank = tank; keys = Keys.in(registries); }

    @Override protected Pending createSnapshot() { return pending; }
    @Override protected void revertToSnapshot(Pending snapshot) { pending = snapshot; }
    @Override protected void onRootCommit(Pending original) {
        Pending change = pending;
        pending = NONE;
        if (change.amount() > 0) tank.insert(change.key(), change.amount(), true);
        else if (change.amount() < 0) tank.extract(change.key(), -change.amount(), true);
    }

    @Override public int size() { return 1; }
    @Override public FluidResource getResource(int index) {
        ResKey key = getAmountAsLong(index) <= 0 ? null : pending.amount() == 0 ? tank.fluid() : pending.key();
        Fluid fluid = key == null ? null : Keys.fluid(key);
        DataComponentPatch patch = fluid == null ? null : keys.patch(key);
        return patch == null ? FluidResource.EMPTY : FluidResource.of(fluid, patch);
    }
    @Override public long getAmountAsLong(int index) { return tank.stored() + pending.amount(); }
    @Override public long getCapacityAsLong(int index, FluidResource resource) { return tank.capacity(); }
    @Override public boolean isValid(int index, FluidResource resource) { return !resource.isEmpty(); }

    /** The key to move, or null if this transaction already moves another fluid. That one has to wait for the next. */
    private @Nullable ResKey key(FluidResource resource, int amount) {
        ResKey key = resource.isEmpty() || amount <= 0 ? null : keys.of(resource.getFluid(), resource.getComponentsPatch());
        return pending.amount() != 0 && !pending.key().equals(key) ? null : key;
    }
    private int change(ResKey key, long n, TransactionContext tx) {
        updateSnapshots(tx);
        pending = new Pending(key, pending.amount() + n);
        return (int) Math.abs(n);
    }

    @Override public int insert(int index, FluidResource resource, int amount, TransactionContext tx) {
        ResKey key = key(resource, amount);
        if (key == null) return 0;
        long then = pending.amount() + amount, n = then <= 0 ? amount : Math.min(amount, tank.insert(key, then, false) - pending.amount());
        return n <= 0 ? 0 : change(key, n, tx);
    }
    @Override public int extract(int index, FluidResource resource, int amount, TransactionContext tx) {
        ResKey key = key(resource, amount);
        if (key == null) return 0;
        long then = amount - pending.amount(), n = then <= 0 ? amount : Math.min(amount, tank.extract(key, then, false) + pending.amount());
        return n <= 0 ? 0 : change(key, -n, tx);
    }
}
