package dev.siliconics.forge.compat;

import appeng.api.config.Actionable;
import appeng.api.networking.storage.IStorageGrid;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IItemList;
import dev.siliconics.core.ResKey;
import dev.siliconics.forge.StorageNetworks;
import dev.siliconics.platform.ResourcePort;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** The whole ME network behind one side of a block. */
final class Ae2Network implements StorageNetworks.Link {
    private final WorldServer level;
    private final BlockPos pos;
    private final EnumFacing side;
    private final Port<?> items, fluids;

    private @Nullable IStorageGrid grid;
    private long looked = -1;

    Ae2Network(WorldServer level, BlockPos pos, EnumFacing side) {
        this.level = level;
        this.pos = pos;
        this.side = side;
        items = new Port<>(ResKey.Kind.ITEM, SiliconicsAe2.items());
        fluids = new Port<>(ResKey.Kind.FLUID, SiliconicsAe2.fluids());
    }

    @Override public @Nullable ResourcePort items() { return grid() == null ? null : items; }
    @Override public @Nullable ResourcePort fluids() { return grid() == null ? null : fluids; }

    /** Its power and channel are looked at once a tick. */
    private @Nullable IStorageGrid grid() {
        long tick = level.getTotalWorldTime();
        if (tick != looked) {
            looked = tick;
            IStorageGrid now = SiliconicsAe2.grid(level, pos, side);
            if (now != grid) items.listed = fluids.listed = -1;
            grid = now;
        }
        return grid;
    }

    private final class Port<T extends IAEStack<T>> extends NetworkPort {
        private final IStorageChannel<T> channel;
        private Map<ResKey, Long> amounts = Map.of();
        private long listed = -1;

        Port(ResKey.Kind kind, IStorageChannel<T> channel) {
            super(level, pos, kind);
            this.channel = channel;
        }

        private @Nullable IMEMonitor<T> storage() {
            IStorageGrid now = grid();
            return now == null ? null : now.getInventory(channel);
        }
        @Override public @Nullable Object source() { return grid == null ? null : List.of(grid, kind); }

        @SuppressWarnings("unchecked")
        @Override long change(ResKey name, long amount, boolean in, boolean commit) {
            IMEMonitor<T> storage = storage();
            T what = storage == null ? null : (T) SiliconicsAe2.stack(name, amount);
            if (what == null) return 0;
            Actionable mode = commit ? Actionable.MODULATE : Actionable.SIMULATE;
            try {
                T out = in ? storage.injectItems(what, mode, SiliconicsAe2.SOURCE) : storage.extractItems(what, mode, SiliconicsAe2.SOURCE);
                long n = out == null ? 0 : out.getStackSize();
                return in ? amount - n : n;
            } finally {
                if (commit) listed = -1;
            }
        }

        /** Reads the grid, once a tick unless something moved. AE2 keeps such a list too, but that one has our own things in it. */
        private Map<ResKey, Long> list() {
            long tick = level.getTotalWorldTime();
            if (listed != tick) {
                listed = tick;
                Map<ResKey, Long> now = new HashMap<>();
                IMEMonitor<T> storage = storage();
                if (storage != null) {
                    IItemList<T> all = storage.getAvailableItems(channel.createList());
                    for (T one : all) {
                        ResKey key = one.getStackSize() <= 0 ? null : SiliconicsAe2.name(one);
                        if (key != null) now.merge(key, one.getStackSize(), Long::sum);
                    }
                }
                amounts = now;
            }
            return amounts;
        }
        @Override public void each(BiConsumer<ResKey, Long> to) { list().forEach(to); }
        @Override public long count(ResKey key) { return list().getOrDefault(key, 0L); }
    }
}
