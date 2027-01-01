package dev.siliconics.automation;

import dev.siliconics.Siliconics;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.Maths;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.Network;
import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/** What the cards of a plate see of the network behind a {@link StorageInterface}: all it keeps, with its true amounts. */
final class InterfacePort implements ResourcePort {
    /** How many kinds in a row the other side may refuse before a move leaves the rest for the next time. */
    private static final int MOST_REFUSED = 48;

    /** Names the things behind a port. Two blocks on one network are one source. */
    record Behind(long network, boolean fluid) {}

    private final StorageInterface at;
    private final boolean fluid;
    /** Where in the list the next move begins. */
    private int next;

    InterfacePort(StorageInterface at, boolean fluid) {
        this.at = at;
        this.fluid = fluid;
    }

    private @Nullable Network open(Right... rights) { return at.open(ForeignPort.asker(), rights); }

    @Override public boolean foreign() { return true; }
    @Override public @Nullable Object source() { return (Object) at.network() instanceof Network n ? new Behind(n.id, fluid) : null; }

    @Override public long insert(ResKey key, long amount, boolean commit) {
        Network n = StorageInterface.suits(key, fluid) ? open(Right.INSERT) : null;
        return n == null ? 0 : at.put(n, key, amount, commit);
    }
    @Override public long extract(ResKey key, long amount, boolean commit) {
        Network n = StorageInterface.suits(key, fluid) ? open(Right.TAKE) : null;
        return n == null ? 0 : at.take(n, key, amount, commit);
    }
    @Override public void each(BiConsumer<ResKey, Long> seen) { if ((Object) open(Right.TAKE) instanceof Network n) StorageInterface.each(n, fluid, seen); }
    @Override public long count(ResKey key) {
        Network n = StorageInterface.suits(key, fluid) ? open(Right.TAKE) : null;
        return n == null ? 0 : n.ownCount(key);
    }

    @Override public long move(ResourcePort to, Predicate<ResKey> filter, long max) { return take(filter, max, to::insert); }

    @Override public long take(Predicate<ResKey> filter, long max, Sink to) {
        Network n = open(Right.TAKE);
        if (n == null) return 0;
        List<ResAmount> kinds = new ArrayList<>();
        StorageInterface.each(n, fluid, (key, all) -> { if (filter.test(key)) kinds.add(new ResAmount(key, all)); });
        int size = kinds.size(), first = size == 0 ? 0 : next % size, refused = 0;
        long moved = 0;
        next = 0;
        for (int i = 0; i < size && moved < max; i++) {
            ResAmount from = kinds.get((first + i) % size);
            ResKey key = from.key();
            long can = at.take(n, key, Math.min(max - moved, from.amount()), false);
            long got = at.take(n, key, can <= 0 ? 0 : Math.min(can, to.offer(key, can, false)), true), done = 0;
            if (got > 0) {
                try {
                    done = Maths.clamp(to.offer(key, got, true), 0, got);
                } finally {
                    long left = got - done - at.put(n, key, got - done, true);
                    if (left > 0) at.drop(key, left);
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

    @Override public long fill(ResKey key, long max, Source from) {
        Network n = StorageInterface.suits(key, fluid) ? open(Right.INSERT) : null;
        if (n == null) return 0;
        // Put in first and drawn after, for exactly what went in, as the source keeps its word.
        long in = at.put(n, key, at.put(n, key, from.draw(key, max, false), false), true), got = 0;
        if (in <= 0) return 0;
        try {
            got = Maths.clamp(from.draw(key, in, true), 0, in);
        } finally {
            if (got < in) undo(n, key, in - got);
        }
        return got;
    }

    /** All ports of this block lead to one network, so it does not matter which of them are given. */
    @Override public boolean fillAll(List<ResourcePort> items, List<ResourcePort> fluids, List<ResAmount> all) {
        // A machine card also takes back what it cannot use, and looks at what is left of the last set.
        Network n = open(Right.INSERT, Right.TAKE);
        if (n == null) return false;
        // Two entries of one kind need room together.
        Map<ResKey, Long> sums = new LinkedHashMap<>();
        for (ResAmount a : all) sums.merge(a.key(), a.amount(), Long::sum);
        for (var a : sums.entrySet()) if (RecipeFiles.is(a.getKey()) || at.put(n, a.getKey(), a.getValue(), false) < a.getValue()) return false;
        Map<ResKey, Long> done = new LinkedHashMap<>();
        boolean filled = false;
        try {
            for (var a : sums.entrySet()) {
                long in = at.put(n, a.getKey(), a.getValue(), true);
                done.put(a.getKey(), in);
                // Each had room alone, but not all of them together.
                if (in < a.getValue()) return false;
            }
            return filled = true;
        } finally {
            if (!filled) done.forEach((key, in) -> undo(n, key, in));
        }
    }

    private void undo(Network n, ResKey key, long amount) {
        long back = at.take(n, key, amount, true);
        if (back < amount) Siliconics.LOG.error("{} of {} could not be taken back out after a move that fell short", amount - back, key);
    }
}
