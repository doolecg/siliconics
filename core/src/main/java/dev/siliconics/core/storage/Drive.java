package dev.siliconics.core.storage;

import dev.siliconics.core.Maths;
import dev.siliconics.core.ResKey;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * One physical drive. On its own it stores things; as a member of an array it only carries the array's
 * membership, and as a hot spare it waits empty.
 */
public final class Drive extends Volume {
    public enum State { HEALTHY, WORN, FAILED, WARM }

    /** Which slot of which array this drive was given, and the array's generation at that moment. */
    public record Membership(UUID array, int slot, long generation) {}

    /** What a drive with a {@link DriveSpec#source} says it holds. Low enough that thousands of them can be added up. */
    public static final long ENDLESS = 1_000_000_000_000_000L;

    private static final double KB_PER_ITEM = 1_000, TICKS_PER_HOUR = 72_000;

    DriveSpec spec;
    /** Wear used so far: KB written for WRITES, ticks powered for HOURS. */
    long wear;
    boolean failed;
    boolean cold;
    Membership member;
    UUID host;
    UUID spareFor;
    UUID wreck;

    Drive(Vault vault, UUID id, DriveSpec spec) {
        super(vault, id);
        this.spec = spec;
    }

    public DriveSpec spec() { return spec; }

    /** The NAS or case this drive sits in, or null. */
    public UUID host() { return host; }

    public Membership membership() { return member; }

    /** True while the drive holds a current slot in an array. */
    public boolean inArray() { return vault.arrayOf(this) != null; }

    /** True if the drive belonged to an array that has since given its slot to another. It counts as blank. */
    public boolean stale() {
        return member != null && vault.array(member.array()) != null && !inArray();
    }

    /** The wreck holding what this drive lost, for the recovery bench, or null. */
    public UUID wreck() { return wreck; }

    /** Number of different things on this drive alone. */
    public int types() { return endless() ? 1 : contents.types(); }

    /** From 1 when new to 0. A failed drive reads 0. */
    public double health() {
        if (failed) return 0;
        return spec.wear() == Wear.NONE ? 1 : Math.max(0, 1 - wear / limit());
    }

    public State state() {
        if (failed) return State.FAILED;
        if (warm()) return State.WARM;
        return health() < vault.settings().wornBelow() ? State.WORN : State.HEALTHY;
    }

    /** Breaks the drive at once. Does nothing while drive failure is off. */
    public void fail() {
        if (failed || vault.settings().mode() == FailureMode.OFF) return;
        failed = true;
        vault.failed(List.of(this));
    }

    /** Makes the drive new again. Contents it still holds, and its place in an array, are kept. */
    public void repair() {
        if (vault.drive(id) != this) return;
        failed = false;
        wear = 0;
        vault.touched(this);
    }

    boolean endless() { return spec.source() != null; }

    @Override void held(BiConsumer<ResKey, Long> seen) {
        if (endless()) seen.accept(spec.source(), ENDLESS);
        else super.held(seen);
    }

    /** An endless drive takes back what it gives, so that it does not fill up the other drives, and nothing else. */
    @Override public long insert(ResKey k, long n, boolean commit) {
        if (!endless()) return super.insert(k, n, commit);
        return online() && k.equals(spec.source()) ? Math.max(0, n) : 0;
    }

    @Override public long extract(ResKey k, long n, boolean commit) {
        if (!endless()) return super.extract(k, n, commit);
        return Maths.clamp(n, 0, count(k));
    }

    @Override public long count(ResKey k) {
        if (!endless()) return super.count(k);
        return online() && k.equals(spec.source()) ? ENDLESS : 0;
    }

    boolean warm() { return spec.needsCold() && !cold; }

    @Override public boolean online() {
        return vault.drive(id) == this && !failed && !warm() && spareFor == null && !inArray();
    }

    @Override public long capacityKb() { return spec.capacityKb(); }

    @Override public long opsPerTick() { return spec.opsPerTick(); }

    @Override void written(long kb) {
        if (wearsByWrites() && wearBy(kb)) vault.failed(List.of(this));
    }

    boolean wearsByWrites() { return spec.wear() == Wear.WRITES; }

    /**
     * Adds wear and reports whether that broke the drive. Only the step that uses up the endurance breaks
     * it, so turning failure on does not at once destroy drives that wore out while it was off.
     */
    boolean wearBy(long units) {
        if (spec.wear() == Wear.NONE || failed || units <= 0) return false;
        long before = wear;
        wear = before > Long.MAX_VALUE - units ? Long.MAX_VALUE : before + units;
        double limit = limit();
        if (vault.settings().mode() == FailureMode.OFF || before >= limit || wear < limit) return false;
        failed = true;
        return true;
    }

    private double limit() {
        double unit = spec.wear() == Wear.WRITES ? KB_PER_ITEM : TICKS_PER_HOUR;
        long mixed = (id.getMostSignificantBits() * 31 + id.getLeastSignificantBits()) * 0x9E3779B97F4A7C15L;
        mixed = (mixed ^ (mixed >>> 32)) * 0xD6E8FEB86659FD93L;
        double offset = ((mixed ^ (mixed >>> 32)) >>> 11) * 0x1.0p-52 - 1;
        return spec.endurance() * unit * (1 + vault.settings().enduranceSpread() * offset);
    }
}
