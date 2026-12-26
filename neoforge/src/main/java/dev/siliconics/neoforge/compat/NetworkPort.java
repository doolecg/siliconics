package dev.siliconics.neoforge.compat;

import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** The items or the fluids of another mod's storage network. That mod moves them with its own calls, which cannot be undone, so each move here is made good if it falls short. */
abstract class NetworkPort implements ResourcePort {
    /** How many kinds in a row the other side may refuse before a move leaves the rest for the next time. */
    private static final int MOST_REFUSED = 48;

    private final ServerLevel level;
    private final BlockPos pos;
    private final Keys keys;
    final ResKey.Kind kind;
    /** Where in the list the next move begins. */
    private int next;

    NetworkPort(ServerLevel level, BlockPos pos, ResKey.Kind kind) {
        this.level = level;
        this.pos = pos;
        this.kind = kind;
        keys = Keys.in(level.registryAccess());
    }

    /** Asks the other mod how much of one thing could go in or come out, or has it move that much. */
    abstract long change(ResKey key, long amount, boolean in, boolean commit);

    private long changed(ResKey key, long amount, boolean in, boolean commit) {
        if (amount <= 0 || key.kind() != kind) return 0;
        // Behind the network may be a plain chest, for which that mod opens a root transaction. Inside that of a pipe it cannot, and the pipe gets nothing.
        boolean inside = Transaction.getLifecycle() == Transaction.Lifecycle.OPEN;
        if (inside && commit) return 0;
        try {
            return Math.max(0, Math.min(amount, change(key, amount, in, commit)));
        } catch (IllegalStateException e) {
            if (!inside) throw e;
            return 0;
        }
    }

    @Override public boolean foreign() { return true; }
    @Override public long insert(ResKey key, long amount, boolean commit) { return changed(key, amount, true, commit); }
    @Override public long extract(ResKey key, long amount, boolean commit) { return changed(key, amount, false, commit); }

    @Override public long move(ResourcePort to, Predicate<ResKey> filter, long max) { return take(filter, max, to::insert); }

    @Override public long take(Predicate<ResKey> filter, long max, Sink to) {
        List<ResAmount> kinds = new ArrayList<>();
        each((key, n) -> { if (filter.test(key)) kinds.add(new ResAmount(key, n)); });
        int size = kinds.size(), first = size == 0 ? 0 : next % size, refused = 0;
        long moved = 0;
        next = 0;
        for (int i = 0; i < size && moved < max; i++) {
            ResAmount from = kinds.get((first + i) % size);
            ResKey key = from.key();
            long can = extract(key, Math.min(max - moved, from.amount()), false);
            long want = can <= 0 ? 0 : Math.min(can, to.offer(key, can, false));
            long got = extract(key, want, true), done = 0;
            if (got > 0) {
                try {
                    done = Math.max(0, Math.min(got, to.offer(key, got, true)));
                } finally {
                    putBack(key, got - done);
                }
            }
            moved += done;
            if (done > 0) next = first + i;
            else if (++refused >= MOST_REFUSED) {
                if (moved == 0) next = first + i + 1;
                break;
            }
        }
        return moved;
    }

    /** Gives back what came out and could not go on. What the network has no room for any more is dropped beside the block. */
    private void putBack(ResKey key, long amount) {
        long left = amount <= 0 ? 0 : amount - insert(key, amount, true);
        if (left <= 0) return;
        ItemStack stack = kind == ResKey.Kind.ITEM ? keys.stack(key, 1) : ItemStack.EMPTY;
        if (stack.isEmpty()) Siliconics.LOG.error("Lost {} of {}: the network at {} gave it out and would not take it back", left, key, pos);
        else for (; left > 0; left -= stack.getMaxStackSize()) Block.popResource(level, pos, stack.copyWithCount((int) Math.min(left, stack.getMaxStackSize())));
    }

    @Override public long fill(ResKey key, long max, Source from) {
        long have = from.draw(key, max, false);
        // Put in first and drawn after, for exactly what went in, as the source keeps its word.
        long in = insert(key, insert(key, have, false), true);
        if (in <= 0) return 0;
        long got = 0;
        try {
            got = Math.max(0, Math.min(in, from.draw(key, in, true)));
        } finally {
            if (got < in) undo(this, key, in - got);
        }
        return got;
    }

    @Override public boolean fillAll(List<ResourcePort> items, List<ResourcePort> fluids, List<ResAmount> all) {
        // Two entries of one kind need room together.
        Map<ResKey, Long> sums = new LinkedHashMap<>();
        for (ResAmount a : all) sums.merge(a.key(), a.amount(), Long::sum);
        for (var a : sums.entrySet()) {
            long left = a.getValue();
            for (ResourcePort to : a.getKey().kind() == ResKey.Kind.ITEM ? items : fluids) if (left > 0) left -= to.insert(a.getKey(), left, false);
            if (left > 0) return false;
        }
        record Put(ResourcePort port, ResKey key, long amount) {}
        List<Put> done = new ArrayList<>();
        boolean filled = false;
        try {
            for (var a : sums.entrySet()) {
                long left = a.getValue();
                for (ResourcePort to : a.getKey().kind() == ResKey.Kind.ITEM ? items : fluids) {
                    long in = left <= 0 ? 0 : to.insert(a.getKey(), left, true);
                    if (in > 0) done.add(new Put(to, a.getKey(), in));
                    left -= in;
                }
                if (left > 0) return false;
            }
            return filled = true;
        } finally {
            if (!filled) for (Put p : done.reversed()) undo(p.port(), p.key(), p.amount());
        }
    }

    private static void undo(ResourcePort from, ResKey key, long amount) {
        long back = from.extract(key, amount, true);
        if (back < amount) Siliconics.LOG.error("{} of {} could not be taken back out after a move that fell short", amount - back, key);
    }
}
