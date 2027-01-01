package dev.siliconics.core.storage;

import dev.siliconics.core.Maths;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A RAID array. Its contents are kept once, under its own UUID; the members only decide whether they can
 * be reached.
 *
 * <p>One host at a time holds the claim on an array: the first to have a current member, for as long as it
 * has one. Members sitting anywhere else count as missing, so a split array is never reachable twice.
 * Each time a slot is given to another drive the generation rises, which leaves the drive that held the
 * slot before with an out of date membership: it is blank, whatever it was.
 *
 * <p>The methods of {@link Store} here ignore which host is asking. A network must use
 * {@link Vault#stores}, whose handles stop working when the claim moves.
 */
public final class RaidArray extends Volume {
    public enum State { HEALTHY, DEGRADED, REBUILDING, OFFLINE }

    /** What one slot contributes now. */
    public enum Bay { OK, REBUILDING, FAILED, MISSING }

    private static final long KB_PER_ITEM = 1_000;

    final RaidLevel level;
    final UUID[] drives;
    final long[] generations;
    /** Items still to be rebuilt in each slot; 0 means the slot holds its full share. */
    final long[] left;
    final Set<UUID> spares = new LinkedHashSet<>();
    long generation;
    UUID host;

    RaidArray(Vault vault, UUID id, RaidLevel level, int slots) {
        super(vault, id);
        this.level = level;
        this.drives = new UUID[slots];
        this.generations = new long[slots];
        this.left = new long[slots];
    }

    public RaidLevel level() { return level; }

    public int slots() { return drives.length; }

    /** The drive a slot belongs to, whether or not it is present. */
    public UUID driveAt(int slot) { return drives[slot]; }

    public UUID host() { return host; }

    public long generation() { return generation; }

    public List<UUID> spares() { return List.copyOf(spares); }

    public Bay bay(int slot) {
        Drive d = member(slot);
        if (d == null || d.failed) return Bay.FAILED;
        if (host == null || !host.equals(d.host) || d.warm()) return Bay.MISSING;
        return left[slot] > 0 ? Bay.REBUILDING : Bay.OK;
    }

    public State state() {
        if (vault.array(id) != this) return State.OFFLINE;
        boolean[] good = new boolean[drives.length];
        boolean whole = true, rebuilding = false;
        for (int i = 0; i < drives.length; i++) {
            Bay bay = bay(i);
            good[i] = bay == Bay.OK;
            whole &= good[i];
            rebuilding |= bay == Bay.REBUILDING;
        }
        if (!level.survives(good)) return State.OFFLINE;
        if (rebuilding) return State.REBUILDING;
        return whole ? State.HEALTHY : State.DEGRADED;
    }

    @Override public boolean online() { return state() != State.OFFLINE; }

    @Override public long capacityKb() {
        long each = memberKb();
        int count = level.dataDrives(drives.length);
        return each > Long.MAX_VALUE / count ? Long.MAX_VALUE : each * count;
    }

    @Override public long opsPerTick() {
        long single = Long.MAX_VALUE;
        for (int i = 0; i < drives.length; i++) {
            Drive d = member(i);
            if (d != null) single = Math.min(single, d.spec.opsPerTick());
        }
        return single == Long.MAX_VALUE ? 0 : level.opsPerTick(single, drives.length);
    }

    /** Ticks until a rebuilding slot is done at the speed of the drives, or 0. */
    public long rebuildTicksLeft(int slot) {
        return left[slot] == 0 ? 0 : Maths.ceilDiv(left[slot], rebuildRate(slot));
    }

    /**
     * Gives a slot to a blank drive sitting in the same host and starts rebuilding it. Allowed only while
     * the array is online and the slot's own drive has failed or gone, so that an offline array can always
     * be brought back by repairing or returning its drives.
     */
    public boolean replace(int slot, UUID driveId) {
        if (slot < 0 || slot >= drives.length || !online()) return false;
        Drive old = member(slot);
        if (old != null && !old.failed && host.equals(old.host)) return false;
        Drive fresh = vault.drive(driveId);
        if (!usable(fresh) || fresh.spareFor != null && !fresh.spareFor.equals(id)) return false;
        assign(slot, fresh);
        vault.settle(this);
        return true;
    }

    /** Sets a blank drive in the same host aside to take over from a failed member. */
    public boolean addSpare(UUID driveId) {
        Drive d = vault.drive(driveId);
        if (vault.array(id) != this || !usable(d) || d.spareFor != null) return false;
        spares.add(driveId);
        d.spareFor = id;
        vault.refresh(d);
        vault.settle(this);
        return true;
    }

    public void removeSpare(UUID driveId) {
        if (!spares.remove(driveId)) return;
        Drive d = vault.drive(driveId);
        // A save with a drive that could not be read.
        if (d == null) return;
        d.spareFor = null;
        vault.refresh(d);
    }

    private boolean usable(Drive d) {
        return d != null && host != null && host.equals(d.host) && !d.failed && !d.inArray()
                && d.contents.types() == 0 && d.spec.capacityKb() >= memberKb();
    }

    /** The drive in a slot, only if its own record agrees that the slot is still its own. */
    Drive member(int slot) {
        Drive d = vault.drive(drives[slot]);
        return d != null && new Drive.Membership(id, slot, generations[slot]).equals(d.member) ? d : null;
    }

    /** Records a drive as the current holder of a slot, under a new generation. */
    void place(int slot, Drive d) {
        generation++;
        drives[slot] = d.id;
        generations[slot] = generation;
        d.member = new Drive.Membership(id, slot, generation);
        d.wreck = null;
    }

    void assign(int slot, Drive d) {
        long work = memberKb() / KB_PER_ITEM;
        Drive old = vault.drive(drives[slot]);
        spares.remove(d.id);
        d.spareFor = null;
        place(slot, d);
        left[slot] = work;
        vault.refresh(d);
        // The drive that held the slot is now blank storage wherever it sits.
        if (old != null) vault.refresh(old);
    }

    /** The smallest member decides the space used on every member. */
    long memberKb() {
        long least = Long.MAX_VALUE;
        for (int i = 0; i < drives.length; i++) {
            Drive d = member(i);
            if (d != null) least = Math.min(least, d.spec.capacityKb());
        }
        return least == Long.MAX_VALUE ? 0 : least;
    }

    /** Whether the data could be read again if every drive that still exists were repaired and put back. */
    boolean canReturn() {
        boolean[] there = new boolean[drives.length];
        for (int i = 0; i < drives.length; i++) there[i] = member(i) != null && left[i] == 0;
        return level.survives(there);
    }

    /** Whether the data still exists, however the drives are spread about. */
    boolean dataSurvives() {
        boolean[] good = new boolean[drives.length];
        for (int i = 0; i < drives.length; i++) {
            Drive d = member(i);
            good[i] = d != null && !d.failed && left[i] == 0;
        }
        return level.survives(good);
    }

    @Override void written(long kb) {
        long share = level == RaidLevel.RAID1 ? kb : Maths.ceilDiv(kb, level.dataDrives(drives.length));
        List<Drive> targets = new ArrayList<>();
        for (int i = 0; i < drives.length; i++) {
            Bay bay = bay(i);
            if (bay == Bay.OK || bay == Bay.REBUILDING) targets.add(member(i));
        }
        List<Drive> broke = new ArrayList<>();
        for (Drive d : targets) {
            if (d.wearsByWrites() && d.wearBy(share)) broke.add(d);
        }
        if (!broke.isEmpty()) vault.failed(broke);
    }

    /** Moves every rebuild on by {@code ticks} and returns the drives that the work broke. */
    List<Drive> rebuild(long ticks) {
        List<Drive> broke = new ArrayList<>();
        for (int i = 0; i < drives.length; i++) {
            if (bay(i) != Bay.REBUILDING) continue;
            long rate = rebuildRate(i);
            long done = ticks > left[i] / rate ? left[i] : rate * ticks;
            long used = Maths.ceilDiv(done, rate);
            left[i] -= done;
            Drive target = member(i);
            if (target.wearsByWrites() && target.wearBy(done * KB_PER_ITEM)) broke.add(target);
            if (level != RaidLevel.RAID5) continue;
            double stress = vault.settings().rebuildStress();
            for (int j = 0; j < drives.length; j++) {
                if (j == i || bay(j) != Bay.OK) continue;
                Drive source = member(j);
                long units = source.wearsByWrites() ? done * KB_PER_ITEM : used;
                if (source.wearBy(Math.round(units * stress))) broke.add(source);
            }
        }
        return broke;
    }

    private long rebuildRate(int slot) {
        long rate = Long.MAX_VALUE;
        for (int i = 0; i < drives.length; i++) {
            Drive d = member(i);
            if (d != null && (i == slot || bay(i) == Bay.OK)) rate = Math.min(rate, d.spec.opsPerTick());
        }
        return rate == Long.MAX_VALUE ? 1 : Math.max(1, rate);
    }
}
