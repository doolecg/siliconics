package dev.siliconics.neoforge.compat;

import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import dev.siliconics.core.ResKey;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

import static dev.siliconics.neoforge.compat.SiliconicsRefinedStorage.ACTOR;

/** The items or fluids of Refined Storage, in the quantities its storage reports. */
final class RefinedStoragePort extends NetworkPort {
    private final Supplier<@Nullable StorageNetworkComponent> storage;
    private final SiliconicsRefinedStorage.ResourceKeys keys;

    RefinedStoragePort(ServerLevel level, BlockPos pos, Supplier<@Nullable StorageNetworkComponent> storage, SiliconicsRefinedStorage.ResourceKeys keys, ResKey.Kind kind) {
        super(level, pos, kind);
        this.storage = storage;
        this.keys = keys;
    }

    @Override public @Nullable Object source() {
        var root = storage.get();
        return root == null ? null : List.of(root, kind);
    }

    @Override long change(ResKey key, long amount, boolean in, boolean commit) {
        var root = storage.get();
        var resource = root == null ? null : keys.resource(key);
        if (resource == null) return 0;
        Action action = commit ? Action.EXECUTE : Action.SIMULATE;
        return in ? root.insert(resource, amount, action, ACTOR) : root.extract(resource, amount, action, ACTOR);
    }

    @Override public void each(BiConsumer<ResKey, Long> seen) {
        var root = storage.get();
        if (root == null) return;
        var plates = SiliconicsRefinedStorage.plateCounts(root);
        for (ResourceAmount entry : root.getAll()) {
            long amount = entry.amount() - plates.getOrDefault(entry.resource(), 0L);
            if (amount <= 0) continue;
            ResKey key = keys.key(entry.resource());
            if (key != null && key.kind() == kind) seen.accept(key, amount);
        }
    }

    @Override public long count(ResKey key) {
        if (key.kind() != kind) return 0;
        var root = storage.get();
        var resource = root == null ? null : keys.resource(key);
        if (resource == null) return 0;
        return Math.max(0, root.get(resource) - SiliconicsRefinedStorage.plateCount(root, resource));
    }
}
