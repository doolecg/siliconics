package dev.siliconics.core.storage;

import dev.siliconics.core.ResKey;
import java.util.Objects;

/**
 * The figures of one drive model.
 *
 * @param capacityKb space in KB; 1 GB is 1,000,000 KB
 * @param opsPerTick items the drive can take in or give out each tick
 * @param endurance hours powered for HOURS, MB written for WRITES (one plain item is 1 MB), unused for NONE
 * @param needsCold true if the drive only works in a running cryostat
 * @param source what the drive gives without end, and then it holds nothing else, or null for a drive that stores things
 */
public record DriveSpec(String id, long capacityKb, long opsPerTick, double endurance, Wear wear, boolean needsCold, ResKey source) {
    public DriveSpec(String id, long capacityKb, long opsPerTick, double endurance, Wear wear, boolean needsCold) {
        this(id, capacityKb, opsPerTick, endurance, wear, needsCold, null);
    }

    public DriveSpec {
        Objects.requireNonNull(id);
        Objects.requireNonNull(wear);
        if (capacityKb < 0 || opsPerTick < 0) throw new IllegalArgumentException("Negative figure for drive " + id);
        if (wear != Wear.NONE && !(endurance > 0)) {
            throw new IllegalArgumentException("Drive " + id + " wears but has no endurance");
        }
    }
}
