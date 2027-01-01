package dev.siliconics.forge.compat;

import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.util.StackListEntry;
import dev.siliconics.core.ResKey;
import dev.siliconics.forge.compat.SiliconicsRefinedStorage.PlateStorage;
import dev.siliconics.forge.compat.SiliconicsRefinedStorage.Things;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/** The items or fluids of Refined Storage, in the quantities its storage reports. */
final class RefinedStoragePort<T> extends NetworkPort {
    private final Supplier<@Nullable INetwork> network;
    private final Things<T> things;
    /** Our names for the entries of its list, which each have a number of their own. */
    private final Map<UUID, ResKey> names = new HashMap<>();

    RefinedStoragePort(ServerLevel level, BlockPos pos, Supplier<@Nullable INetwork> network, Things<T> things) {
        super(level, pos, things.kind());
        this.network = network;
        this.things = things;
    }

    @Override public @Nullable Object source() {
        INetwork n = network.get();
        return n == null ? null : List.of(n, kind);
    }

    @Override long change(ResKey key, long amount, boolean in, boolean commit) {
        INetwork n = network.get();
        int size = (int) Math.min(Integer.MAX_VALUE, amount);
        T thing = n == null ? null : things.make(key, size);
        if (thing == null) return 0;
        // A plate of ours in that network must not answer for what the plate's own network asks here.
        boolean before = SiliconicsRefinedStorage.ours;
        SiliconicsRefinedStorage.ours = true;
        try {
            return in ? things.insert(n, thing, size, commit) : things.extract(n, thing, size, commit);
        } finally {
            SiliconicsRefinedStorage.ours = before;
        }
    }

    @Override public void each(BiConsumer<ResKey, Long> seen) {
        INetwork n = network.get();
        if (n == null) return;
        Map<ResKey, Long> plates = new HashMap<>();
        for (PlateStorage<T> plate : SiliconicsRefinedStorage.plates(things.cache(n))) plate.shown().forEach((key, amount) -> plates.merge(key, amount, Long::sum));
        var all = things.cache(n).getList().getStacks();
        if (names.size() > 2 * all.size() + 256) names.clear();
        for (StackListEntry<T> entry : all) {
            ResKey key = names.computeIfAbsent(entry.getId(), id -> things.name(entry.getStack()));
            if (key == null) continue;
            long amount = things.amount(entry.getStack()) - plates.getOrDefault(key, 0L);
            if (amount > 0) seen.accept(key, amount);
        }
    }

    @Override public long count(ResKey key) {
        INetwork n = key.kind() == kind ? network.get() : null;
        T thing = n == null ? null : things.make(key, 1);
        if (thing == null) return 0;
        long amount = things.cache(n).getList().getCount(thing);
        for (PlateStorage<T> plate : SiliconicsRefinedStorage.plates(things.cache(n))) amount -= plate.shown().getOrDefault(key, 0L);
        return Math.max(0, amount);
    }
}
