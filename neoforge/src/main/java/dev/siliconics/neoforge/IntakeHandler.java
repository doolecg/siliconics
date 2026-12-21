package dev.siliconics.neoforge;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Faces;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.RegistryAccess;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/** An {@link Faces.Intake} as a loader handler: one slot that always looks empty. What arrives waits until the outermost transaction commits. */
final class IntakeHandler<T extends Resource> extends SnapshotJournal<Map<ResKey, Long>> implements ResourceHandler<T> {
    private final Faces.Intake intake;
    private final Function<T, @Nullable ResKey> toKey;
    private final T none;
    private Map<ResKey, Long> pending = Map.of();

    private IntakeHandler(Faces.Intake intake, Function<T, @Nullable ResKey> toKey, T none) { this.intake = intake; this.toKey = toKey; this.none = none; }

    static IntakeHandler<ItemResource> items(Faces.Intake intake, RegistryAccess registries) {
        Keys keys = Keys.in(registries);
        return new IntakeHandler<>(intake, r -> keys.of(r.getItem(), r.getComponentsPatch()), ItemResource.EMPTY);
    }
    static IntakeHandler<FluidResource> fluids(Faces.Intake intake, RegistryAccess registries) {
        Keys keys = Keys.in(registries);
        return new IntakeHandler<>(intake, r -> keys.of(r.getFluid(), r.getComponentsPatch()), FluidResource.EMPTY);
    }

    @Override protected Map<ResKey, Long> createSnapshot() { return pending; }
    @Override protected void revertToSnapshot(Map<ResKey, Long> snapshot) { pending = snapshot; }
    @Override protected void onRootCommit(Map<ResKey, Long> original) {
        Map<ResKey, Long> arrived = pending;
        pending = Map.of();
        arrived.forEach((key, n) -> intake.insert(key, n, true));
    }

    @Override public int size() { return 1; }
    @Override public T getResource(int index) { return none; }
    @Override public long getAmountAsLong(int index) { return 0; }
    @Override public long getCapacityAsLong(int index, T resource) { return Integer.MAX_VALUE; }
    @Override public boolean isValid(int index, T resource) { return !resource.isEmpty(); }
    @Override public int extract(int index, T resource, int amount, TransactionContext tx) { return 0; }

    @Override public int insert(int index, T resource, int amount, TransactionContext tx) {
        ResKey key = resource.isEmpty() || amount <= 0 ? null : toKey.apply(resource);
        if (key == null) return 0;
        long waiting = pending.getOrDefault(key, 0L);
        int n = (int) Math.min(amount, intake.insert(key, waiting + amount, false) - waiting);
        if (n <= 0) return 0;
        updateSnapshots(tx);
        pending = new HashMap<>(pending);
        pending.put(key, waiting + n);
        return n;
    }
}
