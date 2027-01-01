package dev.siliconics.energy;

import dev.siliconics.core.Cell;
import dev.siliconics.core.bank.Windows;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jspecify.annotations.Nullable;

/**
 * Battery banks of one kind that touch, as one store. It keeps one total, and shares that out evenly over the blocks only now and
 * then: before they are saved and before the set changes. A change to the set ends the pool, and the next use makes a new one.
 */
final class BankPool {
    static final int MOST = 512;
    private static final int SHOW_EVERY = 10, LOOK_EVERY = 100, SIGNALS = 15;
    /** Ticks for which a side that brought energy in gets none, so that nothing goes round between the bank and a battery or pipe. */
    static final int GAVE = 40;

    /** Counts what moved in this tick and remembers the one before. */
    private static final class Count {
        private long tick, now, before;

        private void at(long time) {
            if (time == tick) return;
            before = time == tick + 1 ? now : 0;
            now = 0;
            tick = time;
        }
        void add(long time, long fe) { at(time); now += fe; }
        long now(long time) { at(time); return now; }
        /** What this is likely to need yet in this tick, going by the last one. */
        long due(long time) { at(time); return Math.max(0, before - now); }
    }
    private record Target(BankEntity block, Direction side) {}

    /** From the lowest position to the highest, so that shares come out the same however the pool was found. */
    final List<BankEntity> blocks;
    final Flow flow = new Flow();
    final EnergyPort.Held held = new EnergyPort.Held();
    private final BankTier tier;
    /** One block in each chunk, to have every chunk saved. */
    private final List<BankEntity> chunks = new ArrayList<>();
    private final Windows.Plan plan;
    private final Count in = new Count(), out = new Count(), delivered = new Count(), drawn = new Count();
    /** Passes on what the bank pushes into its neighbours, within the limit that is left once pipes and cables had theirs. */
    private final EnergyPort push = new EnergyPort() {
        @Override public long stored() { return stored; }
        @Override public long capacity() { return BankPool.this.capacity(); }
        // Only what a neighbour did not take after all comes back here.
        @Override public long insert(long amount, boolean commit) {
            if (commit) { change(amount); out.add(time(), -amount); flow.out(-amount); }
            return amount;
        }
        @Override public long extract(long amount, boolean commit) { return BankPool.this.extract(amount, commit, true); }
    };
    private BankSettings settings;
    private long stored, ticked = -1;
    private boolean moved;
    private int level = -1, comparator = -1, turn;
    private boolean signal, signalKnown;
    private @Nullable List<Target> targets;
    private long targetsFrom;

    private BankPool(List<BankEntity> found) {
        blocks = found;
        blocks.sort(Comparator.comparing(BlockEntity::getBlockPos));
        tier = blocks.getFirst().tier();
        Map<BankSettings, Integer> votes = new HashMap<>();
        Set<Long> seen = new HashSet<>();
        Set<Cell> cells = new HashSet<>();
        for (BankEntity b : blocks) {
            b.pool = this;
            stored += b.share;
            cells.add(b.at());
            if (b.settings != null) votes.merge(b.settings, 1, Integer::sum);
            if (seen.add(ChunkPos.pack(b.getBlockPos()))) chunks.add(b);
        }
        // Each block remembers the settings of the bank it was in, so most votes are those of the larger one. New blocks have none.
        settings = BankSettings.DEFAULT;
        int most = 0;
        for (BankEntity b : blocks) if (b.settings != null && votes.get(b.settings) > most) { settings = b.settings; most = votes.get(settings); }
        for (BankEntity b : blocks) b.settings = settings;
        plan = Windows.of(cells, BankEntity.RING);
        moved = true;
        settle();
    }

    static BankPool around(BankEntity from) {
        List<BankEntity> found = new ArrayList<>(List.of(from));
        Set<BankEntity> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        seen.add(from);
        ArrayDeque<BankEntity> todo = new ArrayDeque<>(found);
        while (!todo.isEmpty()) for (BankEntity b : todo.remove().touching()) {
            if (found.size() >= MOST || b.pool != null || !seen.add(b)) continue;
            found.add(b);
            todo.add(b);
        }
        return new BankPool(found);
    }

    private long time() { return blocks.getFirst().time(); }
    long stored() { return stored; }
    long capacity() { return blocks.size() * tier.fe.get(); }
    long most() { return blocks.size() * tier.rate.get(); }
    BankSettings settings() { return settings; }
    void settings(BankSettings next) {
        settings = next;
        for (BankEntity b : blocks) { b.settings = next; b.setChanged(); }
    }
    long limitIn() { return BankSettings.limit(settings.in(), most()); }
    long limitOut() { return BankSettings.limit(settings.out(), most()); }

    private boolean allows(BankSettings.When when) {
        if (when.needsSignal() && !signalKnown) {
            signal = blocks.stream().anyMatch(BankEntity::signalled);
            signalKnown = true;
        }
        return when.allows(signal);
    }
    /** A block beside one of these changed. */
    void neighboursChanged() {
        signalKnown = false;
        targets = null;
    }

    // ------------------------------------------------------------------ energy
    /** The first block on the power grid, which stands for all of them there. */
    @Nullable BankEntity leader() {
        for (BankEntity b : blocks) if (b.cell().id() != 0) return b;
        return null;
    }
    /** FE a tick to ask of the power grid. */
    long wants() {
        // The grid plans half a second ahead, so there has to be room for all of that.
        return allows(settings.takes()) ? Math.max(0, Math.min(limitIn(), (capacity() - stored) / 10)) : 0;
    }
    /** What a power cable brought always goes in, because its source has already paid. */
    void deliver(long fe) {
        if (fe <= 0) return;
        in.add(time(), fe);
        delivered.add(time(), fe);
        flow.in(fe);
        change(fe);
    }
    long insert(long amount, boolean commit) {
        if (!allows(settings.takes())) return 0;
        long now = time(), n = Math.max(0, Math.min(Math.min(amount, capacity() - stored), limitIn() - in.now(now) - delivered.due(now)));
        if (commit && n > 0) { in.add(now, n); flow.in(n); change(n); }
        return n;
    }
    long extract(long amount, boolean commit, boolean pushing) {
        if (!allows(settings.gives())) return 0;
        long now = time(), n = Math.max(0, Math.min(Math.min(amount, stored), limitOut() - out.now(now) - (pushing ? drawn.due(now) : 0)));
        if (commit && n > 0) {
            out.add(now, n);
            if (!pushing) drawn.add(now, n);
            flow.out(n);
            change(-n);
        }
        return n;
    }
    /** Without limits, for whoever has the store itself in hand. */
    long put(long amount, boolean commit) {
        long n = Math.max(0, Math.min(amount, capacity() - stored));
        if (commit && n > 0) change(n);
        return n;
    }
    long take(long amount, boolean commit) {
        long n = Math.max(0, Math.min(amount, stored));
        if (commit && n > 0) change(-n);
        return n;
    }
    Runnable undo() {
        long before = stored;
        return () -> change(before - stored);
    }
    private void change(long n) {
        stored += n;
        if (moved) return;
        moved = true;
        for (BankEntity b : chunks) b.setChanged();
    }

    /** Shares the energy out evenly, to the last FE. */
    void settle() {
        if (!moved) return;
        moved = false;
        long left = stored;
        for (int i = 0; i < blocks.size(); i++) {
            long share = left / (blocks.size() - i);
            left -= share;
            blocks.get(i).give(share);
        }
    }
    void dissolve() {
        settle();
        for (BankEntity b : blocks) if (b.pool == this) b.pool = null;
    }

    // ------------------------------------------------------------------ each tick
    /** Called by every block, because any one of them may stand in a chunk that is loaded but does not tick. */
    void tick(ServerLevel world) {
        long now = world.getGameTime();
        if (now == ticked) return;
        ticked = now;
        if (level < 0 || now % SHOW_EVERY == 0) show(world);
        push(world, now);
    }

    private void show(ServerLevel world) {
        double exact = (double) stored / capacity() * plan.rows();
        int next = Windows.level(stored, capacity(), plan.rows());
        // A level near the edge of a row stays where it is, so that it does not flicker.
        if (level < 0 || next != level && (next == 0 || next == plan.rows() || level == 0 || level == plan.rows() || Math.abs(exact - level) > 0.6)) {
            level = next;
            for (BankEntity b : blocks) b.show(plan.panes().getOrDefault(b.at(), Map.of()), Windows.lit(plan, level, b.getBlockPos().getY()));
        }
        int sound = EnergyStore.humStep(blocks.getFirst().humming(), flow.rates(world.getGameTime()), most());
        for (BankEntity b : blocks) b.humming(sound);
        int power = signal();
        if (power == comparator) return;
        comparator = power;
        for (BankEntity b : blocks) world.updateNeighbourForOutputSignal(b.getBlockPos(), b.getBlockState().getBlock());
    }
    /** What a comparator reads: 0 only when empty and 15 only when full. */
    int signal() { return Windows.level(stored, capacity(), SIGNALS); }

    private void push(ServerLevel world, long now) {
        if (stored <= 0 || !allows(settings.gives())) return;
        // Now and then anew, because a chunk beside the bank may have been loaded since, which tells nobody.
        if (targets == null || now - targetsFrom >= LOOK_EVERY) { targets = targets(world); targetsFrom = now; }
        int n = targets.size();
        if (n == 0) return;
        turn = (turn + 1) % n;
        // Who takes less than an equal share leaves the rest to the others in the second round.
        for (int round = 0; round < 2; round++) for (int i = 0; i < n; i++) {
            long left = push.extract(Long.MAX_VALUE, false);
            if (left <= 0) return;
            Target t = targets.get((turn + i) % n);
            if (now - t.block.gave(t.side) < GAVE || !world.isLoaded(t.block.getBlockPos().relative(t.side))) continue;
            EnergyPort to = t.block.neighbour(world, t.side).energy();
            if (to != null) EnergyPort.move(push, to, Math.ceilDiv(left, n - i));
        }
    }
    private List<Target> targets(ServerLevel world) {
        List<Target> found = new ArrayList<>();
        for (BankEntity b : blocks) for (Direction side : Direction.values()) {
            BlockPos next = b.getBlockPos().relative(side);
            if (!world.isLoaded(next) || world.getBlockState(next).isAir()) continue;
            // Stores never fill each other, and the far end of a link may be a store, even this one.
            BlockEntity there = world.getBlockEntity(next);
            if (there instanceof EnergyStore || there instanceof Faces.Proxy) continue;
            if (there != null || b.neighbour(world, side).energy() != null) found.add(new Target(b, side));
        }
        return found;
    }
}
