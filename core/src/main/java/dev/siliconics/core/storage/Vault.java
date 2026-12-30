package dev.siliconics.core.storage;

import dev.siliconics.core.ResKey;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * Every drive, array and wreck in a world: the world saved data behind the drive items. A host is a NAS or
 * computer case, named by its own UUID. Used from the server thread only.
 */
public final class Vault {
    private final Map<UUID, Drive> drives = new LinkedHashMap<>();
    private final Map<UUID, RaidArray> arrays = new LinkedHashMap<>();
    private final Map<UUID, Wreck> wrecks = new LinkedHashMap<>();
    private final Map<UUID, Set<UUID>> mounts = new HashMap<>();
    private final Map<UUID, StorageIndex> indexes = new HashMap<>();
    /** What destroyed drives lost, until {@link #drainChanged} has told it, so that the saved copy goes too. */
    private final Map<UUID, Map<ResKey, Long>> gone = new LinkedHashMap<>();
    private StorageSettings settings;
    /** Where moves to and from the blocks of the world are written down, or null. */
    Journal journal;

    public Vault(StorageSettings settings) {
        this.settings = Objects.requireNonNull(settings);
    }

    public StorageSettings settings() { return settings; }

    public void settings(StorageSettings settings) { this.settings = Objects.requireNonNull(settings); }

    /** From now on every change of a drive or array made while the journal has a place goes into it. */
    public void journal(Journal journal) { this.journal = journal; }

    public Drive drive(UUID id) { return drives.get(id); }

    public RaidArray array(UUID id) { return arrays.get(id); }

    public Wreck wreck(UUID id) { return wrecks.get(id); }

    public List<Wreck> wrecks() { return List.copyOf(wrecks.values()); }

    /**
     * The drive under this UUID, made blank if there is none. An existing drive is never reset; it only
     * takes new figures for the same model, so that a config change reaches drives already in the world.
     */
    public Drive create(UUID id, DriveSpec spec) {
        Drive d = drives.computeIfAbsent(id, key -> new Drive(this, key, spec));
        if (d.spec.id().equals(spec.id())) d.spec = spec;
        return d;
    }

    /**
     * Puts a drive in a host. Refused for an unknown drive and for one already in another host, so a copied
     * drive item is useless while the original is in use.
     */
    public boolean mount(UUID host, UUID driveId) {
        Objects.requireNonNull(host);
        Drive d = drives.get(driveId);
        if (d == null || d.host != null && !d.host.equals(host)) return false;
        if (d.host == null) {
            d.host = host;
            d.lastHost = host;
            mounts.computeIfAbsent(host, key -> new LinkedHashSet<>()).add(driveId);
        }
        touched(d);
        return true;
    }

    public void unmount(UUID host, UUID driveId) {
        Drive d = drives.get(driveId);
        if (d == null || !host.equals(d.host)) return;
        takeOut(d);
        touched(d);
    }

    /** For a host that has been broken or removed. */
    public void unmountAll(UUID host) {
        for (UUID id : mounted(host)) unmount(host, id);
    }

    /**
     * Makes an array from empty, working drives that are loose or already in {@code host}, and mounts them
     * there. Slot numbers follow the list.
     *
     * @throws IllegalArgumentException if the level does not allow that many drives, or any drive is
     *     unknown, listed twice, failed, holding items, in an array, a spare, or elsewhere
     */
    public RaidArray createArray(UUID arrayId, RaidLevel level, UUID host, List<UUID> driveIds) {
        Objects.requireNonNull(host);
        if (arrays.containsKey(arrayId)) throw new IllegalArgumentException("Array " + arrayId + " already exists");
        if (!level.allows(driveIds.size())) {
            throw new IllegalArgumentException(level + " cannot use " + driveIds.size() + " drives");
        }
        if (new LinkedHashSet<>(driveIds).size() != driveIds.size()) {
            throw new IllegalArgumentException("A drive is listed twice");
        }
        for (UUID id : driveIds) {
            Drive d = drives.get(id);
            if (d == null || d.failed || d.inArray() || d.spareFor != null || d.types() > 0
                    || d.host != null && !d.host.equals(host)) {
                throw new IllegalArgumentException("Drive " + id + " cannot join an array");
            }
        }
        for (UUID id : driveIds) mount(host, id);
        RaidArray a = new RaidArray(this, arrayId, level, driveIds.size());
        arrays.put(arrayId, a);
        for (int i = 0; i < driveIds.size(); i++) {
            Drive d = drives.get(driveIds.get(i));
            d.publish(null);
            a.place(i, d);
        }
        settle(a);
        return a;
    }

    /** Breaks up an array that holds nothing, leaving its drives blank. */
    public boolean dissolve(UUID arrayId) {
        RaidArray a = arrays.get(arrayId);
        if (a == null || a.contents.types() > 0) return false;
        destroy(a);
        return true;
    }

    /**
     * Gives up on an offline array: its contents move to a wreck, from which a snapshot or the recovery
     * bench can bring them back, and its drives become blank.
     */
    public boolean writeOff(UUID arrayId) {
        RaidArray a = arrays.get(arrayId);
        if (a == null || a.online()) return false;
        destroy(a);
        return true;
    }

    /**
     * Records that a drive item no longer exists. What it held on its own moves to a wreck and the UUID
     * starts again blank, so a copy of the item finds nothing.
     */
    public void destroyDrive(UUID id) {
        Drive d = drives.get(id);
        if (d == null) return;
        RaidArray a = arrayOf(d);
        takeOut(d);
        drives.remove(id);
        d.publish(null);
        d.failed = true;
        if (a == null) wreckContents(d);
        // No repair brings back a drive that is gone, so an array that needed it is as lost as a single drive.
        else if (!a.canReturn()) destroy(a);
        else afterLoss(a);
        Map<ResKey, Long> lost = d.contents.drainChanged();
        if (!lost.isEmpty()) gone.computeIfAbsent(id, key -> new LinkedHashMap<>()).putAll(lost);
    }

    /** Handles to what a host can store in: its loose drives, and the arrays it holds the claim on. */
    public List<Store> stores(UUID host) {
        List<Store> out = new ArrayList<>();
        for (Volume v : volumes(host)) out.add(new Handle(host, v));
        return out;
    }

    /** The arrays a host holds the claim on. */
    public List<RaidArray> arrays(UUID host) {
        return volumes(host).stream().filter(v -> v instanceof RaidArray).map(v -> (RaidArray) v).toList();
    }

    /** Keeps {@code index} in step with everything this host can reach, until {@link #leave}. */
    public void join(UUID host, StorageIndex index) {
        indexes.put(host, Objects.requireNonNull(index));
        refreshHost(host);
    }

    public void leave(UUID host) {
        indexes.remove(host);
        refreshHost(host);
    }

    /** Tells a host's quantum drives whether its cryostat is cold. A newly mounted drive is warm. */
    public void setCold(UUID host, boolean cold) {
        for (UUID id : mounted(host)) {
            Drive d = drives.get(id);
            if (d.spec.needsCold() && d.cold != cold) {
                d.cold = cold;
                touched(d);
            }
        }
    }

    /** Lets {@code ticks} of powered time pass for a host: wear by hours, then its rebuilds. */
    /** Returns whether drive or array metadata needs saving. */
    public boolean tick(UUID host, long ticks) {
        if (ticks <= 0) return false;
        boolean changed = false;
        List<Drive> broke = new ArrayList<>();
        for (UUID id : mounted(host)) {
            Drive d = drives.get(id);
            long before = d.wear;
            if (d.spec.wear() == Wear.HOURS && d.wearBy(ticks)) broke.add(d);
            changed |= d.wear != before;
        }
        if (!broke.isEmpty()) failed(broke);
        for (Volume v : volumes(host)) {
            if (!(v instanceof RaidArray a) || a.state() != RaidArray.State.REBUILDING) continue;
            changed = true;
            List<Drive> stressed = a.rebuild(ticks);
            if (stressed.isEmpty()) settle(a);
            else failed(stressed);
        }
        return changed;
    }

    /** Lists what these hosts can reach now. */
    public Snapshot snapshot(Collection<UUID> hosts) {
        return new Snapshot(held(hosts), Set.copyOf(hosts));
    }

    /** What {@link #restore} would return if there were room for it all. */
    public Map<ResKey, Long> restorable(Snapshot snapshot, Collection<UUID> hosts) {
        Map<ResKey, Long> out = new LinkedHashMap<>();
        List<Wreck> from = wrecksFor(snapshot, hosts);
        snapshot.missing(held(hosts)).forEach((k, want) -> {
            long found = 0;
            for (Wreck w : from) found += Math.min(want - found, w.count(k));
            if (found > 0) out.put(k, found);
        });
        return out;
    }

    /**
     * Moves what is missing back into these hosts' stores, out of the wrecks of losses on the snapshot's
     * hosts or on these. Returns what was moved; anything that did not fit stays for another try.
     * {@link Snapshot} explains why this cannot copy items.
     */
    public Map<ResKey, Long> restore(Snapshot snapshot, Collection<UUID> hosts) {
        List<Store> into = new ArrayList<>();
        for (UUID host : new LinkedHashSet<>(hosts)) into.addAll(stores(host));
        List<Wreck> from = wrecksFor(snapshot, hosts);
        Map<ResKey, Long> moved = new LinkedHashMap<>();
        // Wrecks are saved with the drives, so this is no move that a place of the world has the other half of.
        quietly(() -> restorable(snapshot, hosts).forEach((k, want) -> {
            long left = want;
            for (Wreck w : from) {
                for (Store store : into) {
                    long n = store.insert(k, Math.min(left, w.count(k)), true);
                    w.contents.remove(k, n);
                    left -= n;
                }
            }
            if (left < want) moved.put(k, want - left);
        }));
        from.forEach(this::prune);
        return moved;
    }

    private void quietly(Runnable inside) {
        if (journal == null) inside.run();
        else journal.quietly(inside);
    }

    /**
     * The contents that changed since the last call, by drive, array or wreck, a count of 0 meaning the key
     * has gone. A UUID that {@link #save} no longer lists has gone altogether.
     */
    public Map<UUID, Map<ResKey, Long>> drainChanged() {
        Map<UUID, Map<ResKey, Long>> out = new LinkedHashMap<>(gone);
        gone.clear();
        BiConsumer<UUID, Contents> drain = (id, contents) -> {
            Map<ResKey, Long> changes = contents.drainChanged();
            // A copy of a destroyed drive may already hold something new under the same UUID.
            if (!changes.isEmpty()) out.computeIfAbsent(id, key -> new LinkedHashMap<>()).putAll(changes);
        };
        drives.values().forEach(d -> drain.accept(d.id, d.contents));
        arrays.values().forEach(a -> drain.accept(a.id, a.contents));
        wrecks.values().forEach(w -> drain.accept(w.id, w.contents));
        return out;
    }

    /** With {@code withContents} false the content maps are empty, for use with {@link #drainChanged}. */
    public VaultSave save(boolean withContents) {
        List<VaultSave.DriveSave> savedDrives = new ArrayList<>();
        for (Drive d : drives.values()) {
            savedDrives.add(new VaultSave.DriveSave(d.id, d.spec, d.wear, d.failed, d.cold, d.member, d.host,
                    d.lastHost, d.spareFor, d.wreck, withContents ? d.contents.save() : Map.of()));
        }
        List<VaultSave.ArraySave> savedArrays = new ArrayList<>();
        for (RaidArray a : arrays.values()) {
            List<VaultSave.SlotSave> slots = new ArrayList<>();
            for (int i = 0; i < a.slots(); i++) {
                slots.add(new VaultSave.SlotSave(a.drives[i], a.generations[i], a.left[i]));
            }
            savedArrays.add(new VaultSave.ArraySave(a.id, a.level, a.generation, slots, a.spares(), a.host,
                    a.lastHost, withContents ? a.contents.save() : Map.of()));
        }
        List<VaultSave.WreckSave> savedWrecks = new ArrayList<>();
        for (Wreck w : wrecks.values()) {
            savedWrecks.add(new VaultSave.WreckSave(w.id, w.volume, w.host,
                    w.owed == null ? null : new LinkedHashMap<>(w.owed),
                    withContents ? w.contents.save() : Map.of()));
        }
        return new VaultSave(savedDrives, savedArrays, savedWrecks);
    }

    /** The save must carry its contents. Networks join again afterwards. */
    public static Vault load(VaultSave save, StorageSettings settings) {
        Vault vault = new Vault(settings);
        for (VaultSave.DriveSave s : save.drives()) {
            Drive d = new Drive(vault, s.id(), s.spec());
            d.wear = s.wear();
            d.failed = s.failed();
            d.cold = s.cold();
            d.member = s.member();
            d.host = s.host();
            d.lastHost = s.lastHost();
            d.spareFor = s.spareFor();
            d.wreck = s.wreck();
            d.contents.load(s.contents());
            vault.drives.put(d.id, d);
            if (d.host != null) vault.mounts.computeIfAbsent(d.host, key -> new LinkedHashSet<>()).add(d.id);
        }
        for (VaultSave.ArraySave s : save.arrays()) {
            RaidArray a = new RaidArray(vault, s.id(), s.level(), s.slots().size());
            for (int i = 0; i < s.slots().size(); i++) {
                VaultSave.SlotSave slot = s.slots().get(i);
                a.drives[i] = slot.drive();
                a.generations[i] = slot.generation();
                a.left[i] = slot.left();
            }
            a.generation = s.generation();
            a.spares.addAll(s.spares());
            a.host = s.host();
            a.lastHost = s.lastHost();
            a.contents.load(s.contents());
            vault.arrays.put(a.id, a);
        }
        for (VaultSave.WreckSave s : save.wrecks()) {
            Wreck w = new Wreck(vault, s.id(), s.volume(), s.host());
            if (s.owed() != null) w.owed = new LinkedHashMap<>(s.owed());
            w.contents.load(s.contents());
            vault.wrecks.put(w.id, w);
        }
        // Up to 1.3.0 an array whose drives had all been destroyed was kept, out of reach of every backup.
        for (RaidArray a : List.copyOf(vault.arrays.values())) if (!a.canReturn()) vault.destroy(a);
        return vault;
    }

    /** The array whose slot this drive holds now, or null. */
    RaidArray arrayOf(Drive d) {
        if (d.member == null) return null;
        RaidArray a = arrays.get(d.member.array());
        return a != null && d.member.slot() < a.slots() && a.member(d.member.slot()) == d ? a : null;
    }

    /** Something about a drive changed: bring its array and the indexes up to date. */
    void touched(Drive d) {
        RaidArray a = arrayOf(d);
        if (a != null) settle(a);
        refresh(d);
    }

    /** Moves the claim, starts spares and updates the index after anything that may change an array. */
    void settle(RaidArray a) {
        if (arrays.get(a.id) != a) return;
        claim(a);
        startSpares(a);
        a.publish(a.host != null && a.online() ? indexes.get(a.host) : null);
    }

    void refresh(Drive d) {
        d.publish(d.host != null && d.online() ? indexes.get(d.host) : null);
    }

    /** Deals with drives that have just broken, all together so that one event is judged once. */
    void failed(List<Drive> broke) {
        Set<RaidArray> hit = new LinkedHashSet<>();
        for (Drive d : broke) {
            leaveSpares(d);
            RaidArray a = arrayOf(d);
            if (a != null) {
                hit.add(a);
                continue;
            }
            if (settings.mode() == FailureMode.PERMANENT) {
                UUID lost = wreckContents(d);
                if (lost != null) d.wreck = lost;
            }
            refresh(d);
        }
        hit.forEach(this::afterLoss);
    }

    void prune(Wreck w) {
        if (w.contents.types() == 0) wrecks.remove(w.id, w);
    }

    private void afterLoss(RaidArray a) {
        if (settings.mode() == FailureMode.PERMANENT && !a.dataSurvives()) destroy(a);
        else settle(a);
    }

    private void destroy(RaidArray a) {
        List<Drive> members = new ArrayList<>();
        for (int i = 0; i < a.slots(); i++) {
            Drive d = a.member(i);
            if (d != null) members.add(d);
        }
        UUID lost = wreckContents(a);
        for (UUID id : a.spares()) a.removeSpare(id);
        arrays.remove(a.id);
        a.publish(null);
        for (Drive d : members) {
            d.wreck = lost;
            refresh(d);
        }
    }

    private UUID wreckContents(Volume v) {
        if (v.contents.types() == 0) return null;
        Wreck w = new Wreck(this, UUID.randomUUID(), v.id, v.lastHost);
        // A drive may break in the middle of a move. What it loses then went to the wreck and not to the block.
        quietly(() -> v.contents.moveAllTo(w.contents));
        wrecks.put(w.id, w);
        return w.id;
    }

    private void claim(RaidArray a) {
        for (int i = 0; i < a.slots(); i++) {
            Drive d = a.member(i);
            if (d != null && a.host != null && a.host.equals(d.host)) return;
        }
        a.host = null;
        for (int i = 0; i < a.slots() && a.host == null; i++) {
            Drive d = a.member(i);
            if (d != null) a.host = d.host;
        }
        if (a.host != null) a.lastHost = a.host;
    }

    private void startSpares(RaidArray a) {
        if (!a.online()) return;
        for (int i = 0; i < a.slots(); i++) {
            if (a.bay(i) != RaidArray.Bay.FAILED) continue;
            for (UUID id : a.spares()) {
                Drive d = drives.get(id);
                if (a.host.equals(d.host) && !d.failed && !d.warm() && d.spec.capacityKb() >= a.memberKb()) {
                    a.assign(i, d);
                    break;
                }
            }
        }
    }

    private void leaveSpares(Drive d) {
        if (d.spareFor == null) return;
        arrays.get(d.spareFor).spares.remove(d.id);
        d.spareFor = null;
    }

    private void takeOut(Drive d) {
        leaveSpares(d);
        if (d.host == null) return;
        mounts.get(d.host).remove(d.id);
        d.host = null;
        d.cold = false;
    }

    private List<UUID> mounted(UUID host) {
        return List.copyOf(mounts.getOrDefault(host, Set.of()));
    }

    private Set<Volume> volumes(UUID host) {
        Set<Volume> out = new LinkedHashSet<>();
        for (UUID id : mounted(host)) {
            Drive d = drives.get(id);
            RaidArray a = arrayOf(d);
            if (a == null) {
                if (d.spareFor == null) out.add(d);
            } else if (host.equals(a.host)) {
                out.add(a);
            }
        }
        return out;
    }

    private void refreshHost(UUID host) {
        for (UUID id : mounted(host)) {
            Drive d = drives.get(id);
            RaidArray a = arrayOf(d);
            if (a != null) settle(a);
            refresh(d);
        }
    }

    private Map<ResKey, Long> held(Collection<UUID> hosts) {
        Map<ResKey, Long> out = new LinkedHashMap<>();
        for (UUID host : new LinkedHashSet<>(hosts)) {
            for (Volume v : volumes(host)) {
                // What never runs out cannot be lost, and would make every backup too large to keep.
                if (v instanceof Drive d && d.endless()) continue;
                v.each((k, n) -> out.merge(k, n, Math::addExact));
            }
        }
        return out;
    }

    private List<Wreck> wrecksFor(Snapshot snapshot, Collection<UUID> hosts) {
        return wrecks.values().stream()
                .filter(w -> w.host != null && (snapshot.hosts().contains(w.host) || hosts.contains(w.host)))
                .toList();
    }

    /** One host's view of a volume. It goes dead as soon as the volume is no longer that host's. */
    private final class Handle implements Store {
        private final UUID host;
        private final Volume volume;

        Handle(UUID host, Volume volume) {
            this.host = host;
            this.volume = volume;
        }

        private boolean here() {
            return switch (volume) {
                case Drive d -> drives.get(d.id) == d && host.equals(d.host) && d.spareFor == null && arrayOf(d) == null;
                case RaidArray a -> arrays.get(a.id) == a && host.equals(a.host);
            };
        }

        @Override public long insert(ResKey k, long n, boolean commit) { return here() ? volume.insert(k, n, commit) : 0; }
        @Override public long extract(ResKey k, long n, boolean commit) { return here() ? volume.extract(k, n, commit) : 0; }
        @Override public long count(ResKey k) { return here() ? volume.count(k) : 0; }
        @Override public long usedKb() { return here() ? volume.usedKb() : 0; }
        @Override public long capacityKb() { return here() ? volume.capacityKb() : 0; }
        @Override public long opsPerTick() { return here() ? volume.opsPerTick() : 0; }
        @Override public boolean online() { return here() && volume.online(); }

        @Override public void each(BiConsumer<ResKey, Long> seen) {
            if (here()) volume.each(seen);
        }
    }
}
