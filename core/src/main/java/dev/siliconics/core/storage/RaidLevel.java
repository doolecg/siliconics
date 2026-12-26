package dev.siliconics.core.storage;

/** The RAID levels of the NAS, with what each needs, holds and survives. */
public enum RaidLevel {
    RAID0(2), RAID1(2), RAID5(3), RAID6(4), RAID10(4);

    private final int minDrives;

    RaidLevel(int minDrives) {
        this.minDrives = minDrives;
    }

    public int minDrives() { return minDrives; }

    public boolean allows(int drives) {
        return drives >= minDrives && (this != RAID10 || drives % 2 == 0);
    }

    /** How many drives' worth of space an array of {@code drives} members offers. */
    public int dataDrives(int drives) {
        return switch (this) {
            case RAID0 -> drives;
            case RAID1 -> 1;
            case RAID5 -> drives - 1;
            case RAID6 -> drives - 2;
            case RAID10 -> drives / 2;
        };
    }

    /** Whether the data can be read from the slots marked true. RAID 10 mirrors slots 0 and 1, 2 and 3, and so on. */
    boolean survives(boolean[] good) {
        if (this == RAID10) {
            for (int i = 0; i + 1 < good.length; i += 2) {
                if (!good[i] && !good[i + 1]) return false;
            }
            return true;
        }
        int count = 0;
        for (boolean g : good) {
            if (g) count++;
        }
        return count >= dataDrives(good.length);
    }

    /** Items per tick for an array whose slowest member manages {@code single}. */
    long opsPerTick(long single, int drives) {
        long scaled = switch (this) {
            case RAID0 -> single * drives;
            case RAID1 -> single;
            case RAID5 -> single * (drives - 1) / 2;
            case RAID6 -> single * (drives - 2) / 3;
            case RAID10 -> single * drives / 2;
        };
        return Math.max(single, scaled);
    }
}
