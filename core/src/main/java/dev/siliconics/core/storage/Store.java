package dev.siliconics.core.storage;

import dev.siliconics.core.ResKey;
import java.util.function.BiConsumer;

/**
 * Somewhere things are kept. Amounts are items, or thousandths of a bucket for fluids and gas.
 * A store that is not online takes nothing, gives nothing and shows nothing.
 */
public interface Store {
    /** Returns the amount accepted. Changes nothing unless {@code commit} is true. */
    long insert(ResKey k, long n, boolean commit);

    /** Returns the amount taken. Changes nothing unless {@code commit} is true. */
    long extract(ResKey k, long n, boolean commit);

    long count(ResKey k);

    long usedKb();

    long capacityKb();

    /** Items per tick. The store does not meter itself: whoever moves items keeps to this rate. */
    long opsPerTick();

    void each(BiConsumer<ResKey, Long> seen);

    boolean online();

    /**
     * Whether this is what another mod's storage network keeps. It is never offered on to such a network, because two that read
     * each other would count everything twice and pass things round for ever.
     */
    default boolean foreign() { return false; }
}
