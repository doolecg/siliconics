package dev.siliconics.nas;

import dev.siliconics.block.Slots;
import dev.siliconics.core.storage.Wear;
import dev.siliconics.sound.Sounds;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Text;
import dev.siliconics.computer.DriveBay;
import dev.siliconics.computer.DriveItem;
import dev.siliconics.computer.OsLabel;
import dev.siliconics.computer.Part;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.net.Role;
import dev.siliconics.core.sim.PartSpec;
import dev.siliconics.core.sim.PartType;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.core.storage.RaidArray;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.core.storage.Store;
import dev.siliconics.core.storage.Vault;
import dev.siliconics.network.Mount;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Owned;
import dev.siliconics.network.Storage;
import dev.siliconics.network.Warning;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import dev.siliconics.world.Milestones;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * A NAS unit: drive bays, the arrays made from them, and backups. It does not depend on its block, so a rack can
 * hold one too. Methods that return a {@code String} give null when done, or the end of a translation key saying why not.
 */
public class Nas extends NetDevice implements Slots, BackupTarget {
    private static final int SECOND = 20;

    public enum Light { EMPTY, HEALTHY, WORN, FAILED, REBUILDING, FOREIGN }
    public enum Schedule { OFF, HOURLY, DAILY }

    /** A tape being written, or read back. {@code backup} is what is written; {@code wanted} what is read. */
    private record Job(long target, long ticks, long total, Optional<Backup> backup, Optional<UUID> wanted) {
        static final Codec<Job> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("target").forGetter(Job::target), Codec.LONG.fieldOf("ticks").forGetter(Job::ticks), Codec.LONG.fieldOf("total").forGetter(Job::total),
                Backup.CODEC.optionalFieldOf("backup").forGetter(Job::backup), UUIDUtil.CODEC.optionalFieldOf("wanted").forGetter(Job::wanted)).apply(i, Job::new));
        Job passed(long n) { return new Job(target, ticks - n, total, backup, wanted); }
    }

    private final int bays;
    private final Runnable look;
    private final NonNullList<ItemStack> items;
    private final DriveBay bay = new DriveBay(this);
    private int priority, take;
    private int spares;
    private Schedule schedule = Schedule.OFF;
    private long target, lastSnapshot, lastWork;
    private boolean running, spinning, rebuilding;
    /** Whether the block has shown how this is since it loaded. It may have been saved while it ran, and have no power now. */
    private boolean looked, loading;
    private @Nullable Job job;
    private @Nullable UUID packedBackups;
    private String note = "";
    /** Drive ids in the bays at the last change, so that only a drive the player just put in is used to repair an array. */
    private Set<UUID> known = new HashSet<>();
    private String shape = "";
    private List<Light> lights;
    /** What was fine at the last look, so that each fault is told once. */
    private final Set<UUID> sound = new HashSet<>(), reachable = new HashSet<>();
    /** Warnings the owner has not had yet: a bay number from 1, or 0 for an array. */
    private final List<Integer> unsaid = new ArrayList<>();

    /** @param look called on the server when the NAS turns on or off, or should sound different */
    public Nas(BlockEntity host, int slot, int bays, Runnable look) {
        super(host, slot);
        this.bays = bays;
        this.look = look;
        this.items = NonNullList.withSize(bays, ItemStack.EMPTY);
        this.lights = java.util.Collections.nCopies(bays, Light.EMPTY);
    }

    public int bays() { return bays; }
    private Vault vault() { return networks().storage().vault(); }
    private Backups store() { return Backups.of(level().getServer()); }
    private UUID hostId() { return Storage.host(this); }
    private void dirty() { networks().storage().setDirty(); host.setChanged(); }

    // ------------------------------------------------------------------ drives
    private @Nullable PartSpec spec(ItemStack stack) { return host.getLevel() == null ? null : Part.of(host.getLevel().registryAccess(), stack); }

    /** The drive in a bay, or null if the bay is empty or holds a copy of a drive that is somewhere else. */
    public @Nullable Drive drive(int slot) {
        UUID id = DriveItem.id(items.get(slot));
        if (id == null) return null;
        for (int i = 0; i < slot; i++) if (id.equals(DriveItem.id(items.get(i)))) return null;
        Drive d = vault().drive(id);
        return d != null && hostId().equals(d.host()) ? d : null;
    }

    private @Nullable RaidArray arrayOf(@Nullable Drive d) { return d != null && d.inArray() ? vault().array(d.membership().array()) : null; }

    /** The arrays this NAS offers to the network. */
    public List<RaidArray> arrays() {
        Set<RaidArray> out = new LinkedHashSet<>();
        for (int i = 0; i < bays; i++) {
            RaidArray a = arrayOf(drive(i));
            if (a != null && hostId().equals(a.host())) out.add(a);
        }
        return List.copyOf(out);
    }

    /** Whether a bay holds a drive with moving parts. */
    public boolean hardDrives() {
        for (int i = 0; i < bays; i++) {
            Drive d = drive(i);
            if (d != null && d.spec().wear() == Wear.HOURS) return true;
        }
        return false;
    }
    /** Whether an array was being rebuilt at the last look. */
    public boolean rebuilding() { return rebuilding; }

    private boolean isSpareDrive(UUID id) { return arrays().stream().anyMatch(a -> a.spares().contains(id)); }

    /** The bay that holds the drive of an array slot, or -1. */
    public int bayOf(RaidArray a, int slot) {
        for (int i = 0; i < bays; i++) {
            Drive d = drive(i);
            if (d != null && d.id().equals(a.driveAt(slot)) && d.inArray()) return i;
        }
        return -1;
    }

    /** The lamps of all bays at the last look. */
    public List<Light> lights() { return lights; }
    private void relight() {
        List<Light> now = new ArrayList<>();
        for (int i = 0; i < bays; i++) now.add(light(i));
        if (now.equals(lights)) return;
        lights = List.copyOf(now);
        show();
    }

    public Light light(int slot) {
        if (items.get(slot).isEmpty()) return Light.EMPTY;
        Drive d = drive(slot);
        if (d == null) return Light.FOREIGN;
        if (d.state() == Drive.State.FAILED) return Light.FAILED;
        RaidArray a = arrayOf(d);
        if (a != null && !hostId().equals(a.host())) return Light.FOREIGN;
        if (a != null && a.bay(d.membership().slot()) == RaidArray.Bay.REBUILDING) return Light.REBUILDING;
        return d.state() == Drive.State.WORN ? Light.WORN : Light.HEALTHY;
    }

    /** How many more drives may fail, whichever they are, with the data still readable. */
    public int survives(RaidArray a) {
        if (!a.online()) return 0;
        boolean[] good = new boolean[a.slots()];
        int count = 0;
        for (int i = 0; i < a.slots(); i++) if (good[i] = a.bay(i) == RaidArray.Bay.OK) count++;
        return Math.max(0, switch (a.level()) {
            case RAID0 -> 0;
            case RAID1 -> count - 1;
            case RAID5 -> count - (a.slots() - 1);
            case RAID6 -> count - (a.slots() - 2);
            case RAID10 -> {
                int least = 2;
                for (int i = 0; i + 1 < a.slots(); i += 2) least = Math.min(least, (good[i] ? 1 : 0) + (good[i + 1] ? 1 : 0));
                yield least - 1;
            }
        });
    }

    /** Space used by the drives and arrays in this NAS, in KB. */
    public long usedKb() { return vault().stores(hostId()).stream().filter(Store::online).mapToLong(Store::usedKb).sum(); }
    /** Space offered by the drives and arrays in this NAS, in KB. */
    public long capacityKb() { return vault().stores(hostId()).stream().filter(Store::online).mapToLong(Store::capacityKb).sum(); }

    // ------------------------------------------------------------------ arrays
    public static boolean offers(int bays, RaidLevel level) { return bays > 4 || level != RaidLevel.RAID6 && level != RaidLevel.RAID10; }

    /** @param mask one bit for each bay that joins; slot numbers follow the bays */
    public @Nullable String makeArray(RaidLevel level, int mask) {
        if (!offers(bays, level)) return "level_not_here";
        if ((mask & ~((1 << bays) - 1)) != 0) return "drive_unfit";
        if (!level.allows(Integer.bitCount(mask))) return "need_drives";
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < bays; i++) {
            if ((mask & 1 << i) == 0) continue;
            Drive d = drive(i);
            if (d == null || d.state() == Drive.State.FAILED || d.inArray() || d.types() > 0 || isSpareDrive(d.id())) return "drive_unfit";
            ids.add(d.id());
        }
        vault().createArray(UUID.randomUUID(), level, hostId(), ids);
        spares &= ~mask;
        dirty();
        changed();
        watch();
        return null;
    }
    public @Nullable String makeArray(RaidLevel level, int... chosen) {
        int mask = 0;
        for (int i : chosen) mask |= 1 << i;
        return makeArray(level, mask);
    }

    /** An array goes only when it is empty, or when it is offline and the player has been told what that costs. */
    public @Nullable String removeArray(UUID id, boolean confirmed) {
        RaidArray a = arrays().stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
        if (a == null) return "no_array";
        if (a.online() || a.usedKb() == 0) {
            if (!vault().dissolve(id)) return "not_empty";
        } else {
            if (!confirmed) return "confirm";
            if (!vault().writeOff(id)) return "not_empty";
        }
        reachable.remove(id);
        spares = 0;
        dirty();
        changed();
        return null;
    }

    public boolean spare(int slot) { return slot >= 0 && slot < bays && (spares & 1 << slot) != 0; }

    public @Nullable String spare(int slot, boolean on) {
        if (slot < 0 || slot >= bays) return "drive_unfit";
        Drive d = drive(slot);
        if (on) {
            if (arrays().isEmpty()) return "no_array";
            if (d != null && (d.inArray() || d.types() > 0 || d.state() == Drive.State.FAILED)) return "drive_unfit";
            spares |= 1 << slot;
            fitSpares();
        } else {
            spares &= ~(1 << slot);
            if (d != null) for (RaidArray a : arrays()) a.removeSpare(d.id());
        }
        dirty();
        changed();
        return null;
    }

    private void fitSpares() {
        for (int i = 0; i < bays; i++) {
            Drive d = spare(i) ? drive(i) : null;
            if (d == null) continue;
            // A spare that has taken over is an ordinary member, and its bay is free to be chosen again.
            if (d.inArray()) spares &= ~(1 << i);
            else if (!isSpareDrive(d.id())) {
                for (RaidArray a : arrays()) if (a.addSpare(d.id())) break;
            }
        }
    }

    /** Uses a drive the player has just put in for a slot that has lost its own. */
    private void repairWith(Drive fresh) {
        for (RaidArray a : arrays()) {
            for (int i = 0; i < a.slots(); i++) {
                RaidArray.Bay state = a.bay(i);
                if ((state == RaidArray.Bay.FAILED || state == RaidArray.Bay.MISSING) && a.replace(i, fresh.id())) return;
            }
        }
    }

    private void refit() {
        if (id() == 0) return;
        int ports = ports();
        bay.refresh(items);
        Set<UUID> now = new HashSet<>();
        for (int i = 0; i < bays; i++) {
            Drive d = drive(i);
            if (d == null) continue;
            now.add(d.id());
            if (!known.contains(d.id()) && !spare(i) && !d.inArray()) repairWith(d);
        }
        // Backups lie on the drives. They go with the last one to be taken out, and come in with it elsewhere.
        for (UUID id : now) if (!known.contains(id)) store().move(id, hostId());
        if (now.isEmpty() && !known.isEmpty()) store().move(hostId(), known.iterator().next());
        known = now;
        fitSpares();
        dirty();
        if (ports() != ports) portsChanged();
        shape = shape();
        boolean disks = hardDrives();
        if (disks != spinning) { spinning = disks; show(); }
        relight();
    }
    /** Shows a change. While it loads nobody knows yet whether there is power, and what was saved while it ran would be heard to go off and on again. */
    private void show() { if (!loading || wants() <= 0) look.run(); }

    /** What the network has to be told about: which stores this NAS offers. */
    private String shape() {
        StringBuilder out = new StringBuilder();
        for (RaidArray a : arrays()) out.append(a.id()).append(' ');
        for (int i = 0; i < bays; i++) {
            Drive d = drive(i);
            if (d != null) out.append(d.inArray()).append(isSpareDrive(d.id())).append(' ');
        }
        return out.toString();
    }

    /** The block is about to go. Call before the device leaves the network. */
    public void release() {
        if (known.isEmpty()) store().drop(hostId());
        else store().move(hostId(), known.iterator().next());
        releaseDrives();
    }

    public void releaseDrives() {
        bay.release(items);
    }

    // ------------------------------------------------------------------ backups
    public Schedule schedule() { return schedule; }
    public void schedule(Schedule next) { schedule = next; host.setChanged(); }
    public long target() { return target; }
    public void target(long device) { target = device; note = ""; host.setChanged(); }
    /** Why the last action was refused, as the end of a translation key, or empty. */
    public String note() { return note; }
    void note(String why) { note = why; }
    /** 0 to 1 while a tape is written or read, else 0. */
    public double progress() { return job == null || job.total <= 0 ? 0 : 1 - (double) Math.max(0, job.ticks) / job.total; }

    /** The devices in this network that can keep a backup. */
    public List<NetDevice> targets() {
        Network n = network();
        if (n == null) return List.of();
        return n.devices().stream().filter(d -> d != this && d instanceof BackupTarget && n.reaches(this, d, 0)).toList();
    }
    private @Nullable BackupTarget reach(long device) {
        for (NetDevice d : targets()) if (d.id() == device) return (BackupTarget) d;
        return null;
    }

    /** A drive is gone for good, and the backups that went with it. */
    public static void lost(MinecraftServer server, UUID drive) { Backups.of(server).drop(drive); }
    /** The backups that lie on this NAS, whoever made them. */
    public List<Backup> held() { return store().on(hostId()); }
    long heldKb() { return store().sizeKb(hostId()); }

    /** The backups on the chosen target, oldest first. */
    public List<Backup> backups() {
        BackupTarget t = reach(target);
        return t == null ? List.of() : t.backups(store());
    }

    @Override public Map<UUID, Long> room() {
        if (!on()) return Map.of();
        return Map.of(hostId(), Math.max(0, capacityKb() - usedKb() - store().sizeKb(hostId())));
    }
    @Override public boolean slow() { return false; }

    private boolean unreadable() {
        for (int i = 0; i < bays; i++) {
            Drive d = drive(i);
            if (d == null) continue;
            RaidArray a = arrayOf(d);
            if (a != null && hostId().equals(a.host()) && !a.online()) return true;
            if (a == null && d.state() == Drive.State.FAILED && d.types() > 0) return true;
        }
        return false;
    }

    private long ticksFor(Map<ResKey, Long> counts) {
        long items = 0;
        for (var e : counts.entrySet()) items += e.getValue() * e.getKey().unitKb() / 1_000;
        return Math.max(SECOND, items / NasFeature.TAPE_SPEED.get());
    }

    private boolean useless(Backup b) { return vault().restorable(b.snapshot(), b.hosts()).isEmpty(); }

    /** Takes a backup to the target now. A tape takes a while to hold it. */
    public @Nullable String snapshot() {
        note = attempt();
        host.setChanged();
        return note.isEmpty() ? null : note;
    }

    private String attempt() {
        if (!on()) return "no_power";
        BackupTarget t = reach(target);
        if (t == null) return "no_target";
        if (job != null) return "busy";
        // A list taken while something cannot be read would be short, and could push out one that is whole.
        if (unreadable()) return "unreadable";
        Map<ResKey, Long> counts = vault().snapshot(Set.of(hostId())).counts();
        if (counts.isEmpty()) return "nothing";
        Backup backup = new Backup(UUID.randomUUID(), networks().now(), name().getString(), Set.of(hostId()), counts);
        lastSnapshot = networks().now();
        int limit = NasFeature.SNAPSHOTS_KEPT.get();
        if (!t.slow()) return t.keep(store(), backup, limit, this::useless) ? "" : "no_room";
        if (!t.fits(store(), backup, limit, this::useless)) return "no_room";
        long ticks = ticksFor(counts);
        job = new Job(target, ticks, ticks, Optional.of(backup), Optional.empty());
        tapeNoise(t);
        return "";
    }

    /**
     * Brings back what the backup lists and this NAS has lost. Items only ever move out of what was destroyed.
     *
     * @return items moved now; 0 if nothing is missing, or if a tape has to be read first
     */
    public long restore(UUID id) {
        BackupTarget t = reach(target);
        Backup b = t == null ? null : t.backups(store()).stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
        note = !on() ? "no_power" : b == null ? "no_backup" : job != null ? "busy" : "";
        if (!note.isEmpty()) return 0;
        if (!t.slow()) return bringBack(b);
        long ticks = ticksFor(b.counts());
        job = new Job(target, ticks, ticks, Optional.empty(), Optional.of(id));
        tapeNoise(t);
        host.setChanged();
        return 0;
    }

    /** A library is heard when it takes up or puts away a tape. */
    private static void tapeNoise(BackupTarget t) {
        if (t instanceof NetDevice d) Sounds.play(d.level(), d.pos(), Sounds.TAPE);
    }

    private long bringBack(Backup b) {
        long moved = 0;
        for (long n : vault().restore(b.snapshot(), Set.of(hostId())).values()) moved += n;
        if (moved == 0) note = "nothing_lost";
        dirty();
        return moved;
    }

    private void advance(long ticks) {
        if (job == null) return;
        BackupTarget t = reach(job.target);
        // The tape waits while its library is off or cut off.
        if (t == null) return;
        job = job.passed(ticks);
        host.setChanged();
        if (job.ticks > 0) return;
        Job done = job;
        job = null;
        tapeNoise(t);
        if (done.backup.isPresent()) {
            if (!t.keep(store(), done.backup.get(), NasFeature.SNAPSHOTS_KEPT.get(), this::useless)) note = "no_room";
        } else {
            Backup b = t.backups(store()).stream().filter(x -> x.id().equals(done.wanted.orElseThrow())).findFirst().orElse(null);
            if (b == null) note = "no_backup";
            else bringBack(b);
        }
    }

    // ------------------------------------------------------------------ warnings
    private void watch() {
        boolean failed = false;
        for (int i = 0; i < bays; i++) {
            Drive d = drive(i);
            if (d == null) continue;
            if (d.state() != Drive.State.FAILED) sound.add(d.id());
            else if (sound.remove(d.id())) { unsaid.add(i + 1); failed = true; }
        }
        for (RaidArray a : arrays()) {
            if (a.online()) reachable.add(a.id());
            else if (reachable.remove(a.id())) { unsaid.add(0); Sounds.play(level(), pos(), Sounds.ALERT); }
        }
        if (failed) {
            Sounds.driveFailed(level(), pos());
            dev.siliconics.api.Fire.driveFailed(this);
        }
        boolean now = arrays().stream().anyMatch(a -> a.state() == RaidArray.State.REBUILDING);
        if (now != rebuilding) { rebuilding = now; look.run(); }
        relight();
        if (failed && arrays().stream().anyMatch(a -> a.state() == RaidArray.State.DEGRADED || a.state() == RaidArray.State.REBUILDING)) Milestones.reached(level().getServer(), host instanceof Owned o ? o.owner() : null, Milestones.RAID_SURVIVED);
        // A destroyed array is gone altogether; one that moved to another NAS is not this one's concern.
        for (var it = reachable.iterator(); it.hasNext(); ) {
            RaidArray a = vault().array(it.next());
            if (a == null) { it.remove(); unsaid.add(0); }
            else if (!hostId().equals(a.host())) it.remove();
        }
        tell();
    }

    private void tell() {
        if (unsaid.isEmpty()) return;
        UUID owner = host instanceof Owned o ? o.owner() : null;
        if (owner == null) return;
        // An owner who is away reads it when they join, and by then wants to know where.
        boolean here = level().getServer().getPlayerList().getPlayer(owner) != null;
        for (int which : unsaid) {
            Component line = !here ? which == 0 ? Notices.array(name(), level(), pos()) : Notices.bay(name(), which, level(), pos())
                    : which == 0 ? Text.of("nas.warn_array", name()) : Text.of("nas.warn_drive", which, name());
            Notices.tell(level().getServer(), owner, line);
        }
        unsaid.clear();
        host.setChanged();
    }

    @Override public List<Warning> warnings() {
        List<Warning> out = new ArrayList<>(super.warnings());
        for (int i = 0; i < bays; i++) switch (light(i)) {
            case FAILED -> out.add(new Warning(true, Text.of("nas.has_failed", i + 1)));
            case WORN -> out.add(new Warning(false, Text.of("warning.bay_worn", i + 1)));
            case FOREIGN -> out.add(new Warning(false, Text.of("warning.bay_foreign", i + 1)));
            default -> { }
        }
        for (RaidArray a : arrays()) {
            Component level = Text.of("nas.level." + a.level().name().toLowerCase(Locale.ROOT));
            switch (a.state()) {
                case OFFLINE -> out.add(new Warning(true, Text.of("nas.array_offline")));
                case DEGRADED -> out.add(new Warning(false, Text.of("overlay.nas.degraded", level)));
                case REBUILDING -> out.add(new Warning(false, Text.of("overlay.nas.rebuilding", level)));
                case HEALTHY -> { }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ device
    @Override public String kind() { return "siliconics.device.nas"; }
    @Override public Role role() { return Role.END; }
    @Override public int ports() { return bays > 4 ? 2 : 1; }
    @Override public int powerPorts() { return POWER_SOCKETS; }
    @Override public boolean on() { return running; }
    @Override public double wants() {
        double total = NasFeature.NAS_WATTS.get();
        for (ItemStack stack : items) {
            PartSpec p = spec(stack);
            if (p != null && p.type() == PartType.DRIVE) total += p.stat("watts");
        }
        return total;
    }
    @Override public void powered(double watts) {
        boolean now = holds(watts, running);
        if (now == running && looked) return;
        boolean other = now != running;
        running = now;
        looked = true;
        if (other) lastWork = 0;
        look.run();
        if (other) changed();
    }

    /** Which storage fills first. Higher goes first. */
    public int priority() { return priority; }
    public void priority(int to) {
        int next = Math.max(-99, Math.min(99, to));
        if (next == priority) return;
        priority = next;
        host.setChanged();
        changed();
    }
    /** Which storage is emptied first. Higher goes first. */
    public int take() { return take; }
    public void take(int to) {
        int next = Math.max(-99, Math.min(99, to));
        if (next == take) return;
        take = next;
        host.setChanged();
        changed();
    }

    @Override public List<Mount> mounts() {
        if (!running) return List.of();
        return networks().storage().mounts(this, priority, take, key -> true, 0).stream()
                .map(m -> new Mount(m.device(), new Shared(m.store()), m.priority(), m.take(), m.filter(), m.vlan(), m.port(), m.self())).toList();
    }

    /** Backups lie on the same disks, so they take room away from items. */
    private final class Shared implements Store {
        private final Store of;
        Shared(Store of) { this.of = of; }

        @Override public long insert(ResKey k, long n, boolean commit) {
            long kept = store().sizeKb(hostId());
            if (kept > 0) n = Math.min(n, Math.max(0, Nas.this.capacityKb() - Nas.this.usedKb() - kept) / k.unitKb());
            return n <= 0 ? 0 : of.insert(k, n, commit);
        }
        @Override public long extract(ResKey k, long n, boolean commit) { return of.extract(k, n, commit); }
        @Override public long count(ResKey k) { return of.count(k); }
        @Override public long usedKb() { return of.usedKb(); }
        @Override public long capacityKb() { return of.capacityKb(); }
        @Override public long opsPerTick() { return of.opsPerTick(); }
        @Override public void each(BiConsumer<ResKey, Long> seen) { of.each(seen); }
        @Override public boolean online() { return of.online(); }
    }

    @Override public void attached() {
        if (packedBackups != null) {
            store().move(packedBackups, hostId());
            packedBackups = null;
        }
        Set<UUID> there = new HashSet<>();
        for (ItemStack stack : items) if (DriveItem.id(stack) != null) there.add(DriveItem.id(stack));
        // Drives that were already in when the chunk loaded were not just put there.
        known = there;
        loading = true;
        refit();
        loading = false;
    }
    @Override public void joined(Network network) { wake(1); }

    /** Once a second: wear, rebuilds, warnings and backups. */
    @Override public int work(Network network, long now) {
        long passed = lastWork == 0 ? 0 : Math.min(SECOND, now - lastWork);
        lastWork = now;
        vault().tick(hostId(), passed);
        fitSpares();
        dirty();
        watch();
        String next = shape();
        if (!next.equals(shape)) { shape = next; changed(); }
        advance(passed);
        int period = schedule == Schedule.HOURLY ? NasFeature.HOUR_TICKS.get() : schedule == Schedule.DAILY ? NasFeature.DAY_TICKS.get() : 0;
        if (period > 0 && job == null && now - lastSnapshot >= period) {
            lastSnapshot = now;
            snapshot();
        }
        return SECOND;
    }

    @Override public void save(ValueOutput out) {
        super.save(out);
        ContainerHelper.saveAllItems(out.tag(), items, true, out.registries());
        out.putInt("spares", spares);
        out.putInt("priority", priority);
        out.putInt("take", take);
        out.putString("schedule", schedule.name());
        out.putLong("target", target);
        out.putLong("last_snapshot", lastSnapshot);
        out.storeNullable("job", Job.CODEC, job);
        out.storeNullable("packed_backups", UUIDUtil.CODEC, packedBackups);
        out.store("unsaid", Codec.INT.listOf(), List.copyOf(unsaid));
    }
    @Override public void pack(ValueOutput out) {
        super.pack(out);
        if (id() == 0 || store().on(hostId()).isEmpty()) return;
        // Packing consumes the old holder. A copy of the item cannot claim the backups twice.
        UUID holder = UUID.randomUUID();
        store().move(hostId(), holder);
        out.store("packed_backups", UUIDUtil.CODEC, holder);
    }
    @Override public void load(ValueInput in) {
        super.load(in);
        packedBackups = in.read("packed_backups", UUIDUtil.CODEC).orElse(null);
        items.clear();
        ContainerHelper.loadAllItems(in.tag(), items, in.registries());
        spares = in.getIntOr("spares", 0);
        priority = in.getIntOr("priority", 0);
        take = in.getIntOr("take", 0);
        String when = in.getStringOr("schedule", Schedule.OFF.name());
        for (Schedule s : Schedule.values()) if (s.name().equals(when)) schedule = s;
        target = in.getLongOr("target", 0);
        lastSnapshot = in.getLongOr("last_snapshot", 0);
        job = in.read("job", Job.CODEC).orElse(null);
        unsaid.clear();
        unsaid.addAll(in.read("unsaid", Codec.INT.listOf()).orElse(List.of()));
    }

    // ------------------------------------------------------------------ container
    public List<ItemStack> contents() { return items; }
    @Override public ItemStack removeItem(int slot, int count) {
        bay.label(items);
        ItemStack out = ContainerHelper.removeItem(items, slot, count);
        if (!out.isEmpty()) setChanged();
        return out;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { bay.label(items); return ContainerHelper.takeItem(items, slot); }
    @Override public int getMaxStackSize() { return 1; }
    @Override public void setChanged() {
        host.setChanged();
        refit();
    }
    /** Brings the tooltips of the drives up to date. */
    void label() { bay.label(items); }
    @Override public NonNullList<ItemStack> slots() { return items; }
    @Override public boolean stillValid(Player player) { return !host.isRemoved() && Container.stillValidBlockEntity(host, player); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) {
        PartSpec p = spec(stack);
        return p != null && p.type() == PartType.DRIVE && p.stat("cold") == 0 && !OsLabel.on(stack);
    }
}
