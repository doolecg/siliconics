package dev.siliconics.neoforge.compat;

import appeng.api.AECapabilities;
import appeng.api.config.Actionable;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.parts.PartHelper;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.neoforge.StorageNetworks;
import dev.siliconics.platform.ResourcePort;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import org.jspecify.annotations.Nullable;

/** The whole ME network behind one side of a block, such as an ME Interface without settings. With settings it shows its own slots, and those the loader's handlers show as well. */
final class Ae2Network implements StorageNetworks.Link {
    private static final IActionSource SOURCE = IActionSource.empty();

    private final ServerLevel level;
    private final BlockPos pos;
    private final Direction side;
    private final Keys keys;
    private final BlockCapabilityCache<MEStorage, @Nullable Direction> cache;
    private final Port items, fluids;

    private @Nullable MEStorage storage;
    private boolean whole;
    private long looked = -1, listed = -1;
    /** A thing of AE2, how much there was at a look and which look that was. */
    private static final class Seen {
        final @Nullable ResKey name;
        long amount, look;
        Seen(@Nullable ResKey name) { this.name = name; }
    }
    /** All things by their name in AE2. Kept from look to look, as {@link Keys} forgets the oldest, which would be all of them in a list longer than it keeps. */
    private final Map<AEKey, Seen> seen = new HashMap<>();
    private long look;

    Ae2Network(ServerLevel level, BlockPos pos, Direction side) {
        this.level = level;
        this.pos = pos;
        this.side = side;
        keys = Keys.in(level.registryAccess());
        cache = BlockCapabilityCache.create(AECapabilities.ME_STORAGE, level, pos, side);
        items = new Port(ResKey.Kind.ITEM);
        fluids = new Port(ResKey.Kind.FLUID);
    }

    @Override public @Nullable ResourcePort items() { return whole() ? items : null; }
    @Override public @Nullable ResourcePort fluids() { return whole() ? fluids : null; }

    /** Whether the block shows the very storage of the grid it belongs to. Its power and channel are looked at once a tick. */
    private boolean whole() {
        MEStorage now = cache.getCapability();
        long tick = level.getGameTime();
        if (now != storage || tick != looked) {
            if (now != storage) listed = -1;
            storage = now;
            looked = tick;
            whole = now != null && now == ofGrid();
        }
        return whole;
    }

    private @Nullable MEStorage ofGrid() {
        Object host = PartHelper.getPart(level, pos, side);
        if (host == null) host = level.getBlockEntity(pos);
        IGridNode node = host instanceof IActionHost h ? h.getActionableNode() : null;
        return node != null && node.isOnline() ? node.getGrid().getStorageService().getInventory() : null;
    }

    /** Reads the grid, once a tick unless something moved. AE2 keeps such a list too, but in a ring that has our own things in it. */
    private void list() {
        if (listed == level.getGameTime()) return;
        look++;
        if (whole()) {
            int[] found = {0};
            storage.getAvailableStacks().forEach(entry -> {
                if (entry.getLongValue() <= 0) return;
                Seen s = seen.computeIfAbsent(entry.getKey(), what -> new Seen(SiliconicsAe2.name(keys, what)));
                s.amount = entry.getLongValue();
                s.look = look;
                found[0]++;
            });
            if (found[0] < seen.size()) seen.values().removeIf(s -> s.look != look);
        }
        listed = level.getGameTime();
    }

    private final class Port extends NetworkPort {
        Port(ResKey.Kind kind) { super(level, pos, kind); }

        @Override public @Nullable Object source() { return storage == null ? null : List.of(storage, kind); }

        @Override long change(ResKey name, long amount, boolean in, boolean commit) {
            AEKey what = whole() ? SiliconicsAe2.key(keys, name) : null;
            if (what == null) return 0;
            Actionable mode = commit ? Actionable.MODULATE : Actionable.SIMULATE;
            try {
                return in ? storage.insert(what, amount, mode, SOURCE) : storage.extract(what, amount, mode, SOURCE);
            } finally {
                if (commit) listed = -1;
            }
        }

        @Override public void each(BiConsumer<ResKey, Long> to) {
            list();
            seen.values().forEach(s -> { if (here(s)) to.accept(s.name, s.amount); });
        }
        private boolean here(@Nullable Seen s) { return s != null && s.look == look && s.name != null && s.name.kind() == kind; }
        @Override public long count(ResKey key) {
            list();
            AEKey what = key.kind() == kind ? SiliconicsAe2.key(keys, key) : null;
            Seen s = what == null ? null : seen.get(what);
            return here(s) ? s.amount : 0;
        }
    }
}
