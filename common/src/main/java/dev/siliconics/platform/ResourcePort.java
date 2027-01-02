package dev.siliconics.platform;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/** Items or fluids held by a block, through one of its sides. Amounts are items, or thousandths of a bucket. */
public interface ResourcePort {
    /** Takes things in. Must accept on commit whatever it said it would accept in the same tick. */
    interface Sink { long offer(ResKey key, long amount, boolean commit); }
    /** Gives things out. Must give on commit whatever it said it would give in the same tick. */
    interface Source { long draw(ResKey key, long amount, boolean commit); }

    long insert(ResKey key, long amount, boolean commit);
    long extract(ResKey key, long amount, boolean commit);
    void each(BiConsumer<ResKey, Long> seen);

    /** Moves straight into another port. Each kind of thing moves completely or not at all, even if the other block misbehaves. */
    long move(ResourcePort to, Predicate<ResKey> filter, long max);
    /** Takes matching things out of this block and gives them to {@code to}. */
    long take(Predicate<ResKey> filter, long max, Sink to);
    /** Puts up to {@code max} of one thing into this block, drawn from {@code from}. */
    long fill(ResKey key, long max, Source from);

    /**
     * Puts in all of these or none of them. Each goes into the first of the ports for its kind that has room, and what is left into the next.
     */
    boolean fillAll(List<ResourcePort> items, List<ResourcePort> fluids, List<ResAmount> all);

    /** Whether this is the whole storage of another mod's network and not only what one block holds. */
    default boolean foreign() { return false; }
    /** What this port reads, equal for two ports into one network or one block of many, which would otherwise count it twice. Null if it cannot tell. */
    default @Nullable Object source() { return null; }

    /** Stays the same for as long as what this port holds does, or -1 if it cannot tell. Only for comparing with an earlier answer of the same port. */
    default long version() { return -1; }

    default long count(ResKey key) {
        long[] n = {0};
        each((k, amount) -> { if (k.equals(key)) n[0] += amount; });
        return n[0];
    }
}
