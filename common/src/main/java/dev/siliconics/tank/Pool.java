package dev.siliconics.tank;

import dev.siliconics.core.ResKey;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.Tiles;
import dev.siliconics.network.Network;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Tanks that touch and hold the same fluid or chemical, as one. It keeps one total, and shares that out over the blocks only now and then:
 * before they are saved, before the set changes, and to show the level. A change to the set ends the pool, and the next use
 * makes a new one.
 */
final class Pool {
    static final int MOST = 512, SETTLE = 10;

    /** From the lowest block to the highest. */
    final List<TankEntity> tanks;
    /** One tank in each chunk, to have every chunk saved. */
    private final List<TankEntity> chunks = new ArrayList<>();
    /** The tanks through which networks use this pool. */
    private final Set<TankEntity> taps = Collections.newSetFromMap(new IdentityHashMap<>());
    private final long capacity;
    private @Nullable ResKey fluid;
    private long stored;
    private boolean moved;
    /** Whether a tank beside it stayed out, because of what it holds or because the pool was full. */
    private final boolean apart;

    private Pool(List<TankEntity> tanks, boolean apart) {
        this.tanks = tanks;
        this.apart = apart;
        tanks.sort(Comparator.comparingInt(t -> t.getPos().getY()));
        capacity = tanks.size() * Tanks.CAPACITY.get();
        Set<Long> seen = new HashSet<>();
        for (TankEntity t : tanks) {
            t.pool = this;
            if (t.amount > 0) { fluid = t.fluid; stored += t.amount; }
            if (seen.add(Positions.chunkLong(t.getPos()))) chunks.add(t);
        }
        // Blocks that were filled apart find their common level.
        moved = true;
        settle();
    }

    static Pool around(TankEntity from) {
        List<TankEntity> found = new ArrayList<>(List.of(from));
        Set<TankEntity> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        seen.add(from);
        ArrayDeque<TankEntity> todo = new ArrayDeque<>(found);
        ResKey fluid = from.amount > 0 ? from.fluid : null;
        boolean apart = false;
        while (!todo.isEmpty()) for (TankEntity t : todo.remove().beside()) {
            if (seen.contains(t)) continue;
            if (t.pool != null || found.size() >= MOST || t.amount > 0 && fluid != null && !fluid.equals(t.fluid)) { apart = true; continue; }
            if (t.amount > 0) fluid = t.fluid;
            seen.add(t);
            found.add(t);
            todo.add(t);
        }
        return new Pool(found, apart);
    }

    @Nullable ResKey fluid() { return fluid; }
    long stored() { return stored; }
    long capacity() { return capacity; }
    void tap(TankEntity tank, boolean on) { if (on) taps.add(tank); else taps.remove(tank); }

    long insert(ResKey key, long amount, boolean commit, @Nullable Network by) {
        if (!TankEntity.holds(key) || fluid != null && !fluid.equals(key)) return 0;
        long n = Math.min(amount, capacity - stored);
        if (n <= 0) return 0;
        if (commit) change(key, n, by);
        return n;
    }
    long extract(ResKey key, long amount, boolean commit, @Nullable Network by) {
        long n = key.equals(fluid) ? Math.min(amount, stored) : 0;
        if (n <= 0) return 0;
        if (commit) change(key, -n, by);
        return n;
    }

    /** @param by the network that moves this, which keeps its own count */
    private void change(ResKey key, long n, @Nullable Network by) {
        boolean was = fluid != null;
        stored += n;
        fluid = stored > 0 ? key : null;
        if (!moved) {
            moved = true;
            for (TankEntity t : chunks) t.markDirty();
            tanks.getFirst().settleSoon();
        }
        Set<Network> told = Collections.newSetFromMap(new IdentityHashMap<>());
        for (TankEntity t : taps) if (t.network() instanceof Network network && network != by && told.add(network)) network.stored(key, n);
        // A pool that ran dry, or got its first drop, may now belong together with the tanks beside it.
        if (apart && was != (fluid != null)) {
            List<TankEntity> edge = new ArrayList<>();
            for (TankEntity t : tanks) edge.addAll(t.beside());
            dissolve();
            for (TankEntity t : edge) if (t.pool != null) t.pool.dissolve();
        }
    }

    /** Shares the fluid out over the blocks, each layer full before the next one gets any. */
    void settle() {
        if (!moved) return;
        moved = false;
        long left = stored, each = Tanks.CAPACITY.get();
        for (int i = 0, end; i < tanks.size(); i = end) {
            int y = tanks.get(i).getPos().getY();
            for (end = i; end < tanks.size() && tanks.get(end).getPos().getY() == y; ) end++;
            // The last layer also takes what no longer fits because the setting was lowered.
            long layer = end == tanks.size() ? left : Math.min(left, each * (end - i));
            left -= layer;
            for (int k = i; k < end; k++) {
                long share = layer / (end - k);
                layer -= share;
                tanks.get(k).give(fluid, share);
            }
        }
        tellComparators();
    }

    private int signalled = -1;
    /** What a comparator reads: 0 only when empty, 15 only when full. */
    int signal() { return stored <= 0 ? 0 : stored >= capacity ? 15 : 1 + (int) (14 * stored / capacity); }
    private void tellComparators() {
        int now = signal();
        if (now == signalled) return;
        signalled = now;
        for (TankEntity t : tanks) if (t.getWorld() != null) Levels.updateNeighbourForOutputSignal(t.getWorld(), t.getPos(), Tiles.getBlockState(t).getBlock());
    }

    void dissolve() {
        settle();
        for (TankEntity t : tanks) if (t.pool == this) t.pool = null;
        for (TankEntity t : taps) t.mountsChanged();
        taps.clear();
    }
}
