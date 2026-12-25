package dev.siliconics.neoforge;

import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import org.jspecify.annotations.Nullable;

/** The chemicals of a block of another mod, in as many tanks as it has. It shows and moves none that our tanks refuse. */
public interface ChemicalStore {
    int tanks();
    @Nullable ResKey at(int tank);
    long amount(int tank);
    /** Puts this into whichever tanks take it, and returns how much went in. */
    long insert(ResKey key, long amount, boolean commit);
    /** Takes from one tank. Null if nothing came out. */
    @Nullable ResAmount extract(int tank, long amount, boolean commit);
}
