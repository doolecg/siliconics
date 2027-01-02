package dev.siliconics.network;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Config;
import dev.siliconics.Keys;
import dev.siliconics.Saves;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.core.storage.DriveSpec;
import dev.siliconics.core.storage.Journal;
import dev.siliconics.core.storage.RaidLevel;
import dev.siliconics.core.storage.StorageIndex;
import dev.siliconics.core.storage.Store;
import dev.siliconics.core.storage.Vault;
import dev.siliconics.core.storage.VaultSave;
import dev.siliconics.core.storage.VaultSave.ArraySave;
import dev.siliconics.core.storage.VaultSave.DriveSave;
import dev.siliconics.core.storage.VaultSave.SlotSave;
import dev.siliconics.core.storage.VaultSave.WreckSave;
import dev.siliconics.core.storage.Wear;
import dev.siliconics.platform.Platform;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToLongFunction;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.jspecify.annotations.Nullable;

/**
 * Saves the drives and arrays of a world. What each one holds has its own file, so a save writes only those that changed.
 * Machines are known here by the id of their device.
 *
 * <p>Those files are written every few seconds, and each chunk at a moment of its own. So that a server which is killed
 * comes back with drives that match its chests, every move a device makes between a drive and the world goes into a
 * {@link Journal} in the same tick, with the chunk that holds the other half, and so does every save of such a chunk.
 */
public final class Storage extends Saves.Data {
    private static final class Held extends Saves.Data {
        Map<ResKey, Long> counts = new HashMap<>();
        /** The last entry of the journal that these counts include. */
        long journal;
        static final Codec<Held> CODEC = RecordCodecBuilder.create(i -> i.group(
                GraphCodecs.AMOUNTS.fieldOf("held").forGetter(h -> h.counts), Codec.LONG.optionalFieldOf("journal", 0L).forGetter(h -> h.journal)
        ).apply(i, (counts, journal) -> { Held h = new Held(); h.counts = new HashMap<>(counts); h.journal = journal; return h; }));
        /** Format 1 was the list of what is held and nothing else. */
        static final Saves.Step NAMED = new Saves.Step() {
            @Override public <T> Dynamic<T> apply(Dynamic<T> body) { return body.emptyMap().set("held", body); }
        };
        @Override protected Supplier<DataResult<Tag>> frozen(DynamicOps<Tag> ops) {
            Held now = new Held();
            now.counts = new HashMap<>(counts);
            now.journal = journal;
            return () -> CODEC.encodeStart(ops, now);
        }
        static Saves.File<Held> file(UUID volume) { return Saves.file("volume/" + volume, Held::new, CODEC, NAMED); }
    }

    private static final Codec<DriveSpec> SPEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(DriveSpec::id), Codec.LONG.fieldOf("kb").forGetter(DriveSpec::capacityKb), Codec.LONG.fieldOf("ops").forGetter(DriveSpec::opsPerTick),
            Codec.DOUBLE.fieldOf("endurance").forGetter(DriveSpec::endurance), GraphCodecs.names(Wear.class).fieldOf("wear").forGetter(DriveSpec::wear),
            Codec.BOOL.optionalFieldOf("cold", false).forGetter(DriveSpec::needsCold), GraphCodecs.KEY.optionalFieldOf("source").forGetter(s -> maybe(s.source()))
    ).apply(i, (id, kb, ops, endurance, wear, cold, source) -> new DriveSpec(id, kb, ops, endurance, wear, cold, source.orElse(null))));
    private static final Codec<Drive.Membership> MEMBER = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("array").forGetter(Drive.Membership::array), Codec.INT.fieldOf("slot").forGetter(Drive.Membership::slot),
            Codec.LONG.fieldOf("generation").forGetter(Drive.Membership::generation)).apply(i, Drive.Membership::new));
    private static <T> Optional<T> maybe(T value) { return Optional.ofNullable(value); }
    private static final Codec<DriveSave> DRIVE = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(DriveSave::id), SPEC.fieldOf("spec").forGetter(DriveSave::spec), Codec.LONG.fieldOf("wear").forGetter(DriveSave::wear),
            Codec.BOOL.optionalFieldOf("failed", false).forGetter(DriveSave::failed), Codec.BOOL.optionalFieldOf("cold", false).forGetter(DriveSave::cold),
            MEMBER.optionalFieldOf("member").forGetter(d -> maybe(d.member())), UUIDUtil.CODEC.optionalFieldOf("host").forGetter(d -> maybe(d.host())),
            UUIDUtil.CODEC.optionalFieldOf("last_host").forGetter(d -> maybe(d.lastHost())), UUIDUtil.CODEC.optionalFieldOf("spare_for").forGetter(d -> maybe(d.spareFor())),
            UUIDUtil.CODEC.optionalFieldOf("wreck").forGetter(d -> maybe(d.wreck()))
    ).apply(i, (id, spec, wear, failed, cold, member, host, last, spare, wreck) -> new DriveSave(id, spec, wear, failed, cold, member.orElse(null), host.orElse(null), last.orElse(null), spare.orElse(null), wreck.orElse(null), Map.of())));
    /** An empty slot has no drive. */
    private static final Codec<SlotSave> SLOT = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.optionalFieldOf("drive").forGetter(s -> maybe(s.drive())), Codec.LONG.fieldOf("generation").forGetter(SlotSave::generation),
            Codec.LONG.fieldOf("left").forGetter(SlotSave::left)).apply(i, (d, g, l) -> new SlotSave(d.orElse(null), g, l)));
    private static final Codec<ArraySave> ARRAY = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(ArraySave::id), GraphCodecs.names(RaidLevel.class).fieldOf("level").forGetter(ArraySave::level),
            Codec.LONG.fieldOf("generation").forGetter(ArraySave::generation), SLOT.listOf().fieldOf("slots").forGetter(ArraySave::slots),
            UUIDUtil.CODEC.listOf().optionalFieldOf("spares", List.of()).forGetter(ArraySave::spares), UUIDUtil.CODEC.optionalFieldOf("host").forGetter(a -> maybe(a.host())),
            UUIDUtil.CODEC.optionalFieldOf("last_host").forGetter(a -> maybe(a.lastHost()))
    ).apply(i, (id, level, gen, slots, spares, host, last) -> new ArraySave(id, level, gen, slots, spares, host.orElse(null), last.orElse(null), Map.of())));
    private static final Codec<WreckSave> WRECK = RecordCodecBuilder.create(i -> i.group(
            UUIDUtil.CODEC.fieldOf("id").forGetter(WreckSave::id), UUIDUtil.CODEC.fieldOf("volume").forGetter(WreckSave::volume),
            UUIDUtil.CODEC.optionalFieldOf("host").forGetter(w -> maybe(w.host())), GraphCodecs.AMOUNTS.optionalFieldOf("owed").forGetter(w -> maybe(w.owed()))
    ).apply(i, (id, volume, host, owed) -> new WreckSave(id, volume, host.orElse(null), owed.orElse(null), Map.of())));
    private static final Codec<VaultSave> SAVE = RecordCodecBuilder.create(i -> i.group(
            Saves.list(DRIVE).fieldOf("drives").forGetter(VaultSave::drives), Saves.list(ARRAY).fieldOf("arrays").forGetter(VaultSave::arrays),
            Saves.list(WRECK).optionalFieldOf("wrecks", List.of()).forGetter(VaultSave::wrecks)).apply(i, VaultSave::new));
    private static final Saves.File<Storage> FILE = Saves.file("storage", Storage::new, SAVE.xmap(Storage::new, s -> s.vault.save(false)));

    public static final Config.Option<Integer> SAVE_SECONDS = Config.number("storage.saveSeconds", 10, 1, 300, "Seconds between writes of drives that changed, so that a crash loses no more than it does of chests.");
    public static final Config.Option<Boolean> JOURNAL = Config.flag("storage.journal", true, "Write every move between a drive and a block of the world to a journal in the same tick, so that a server that is killed comes back with drives that match its chests.");
    /** Ticks between two looks at which parts of the journal can go. A chunk that was saved has this long to reach the disk. */
    private static final int CHECKPOINT = 600;

    /** The storage of the server that runs, which hears of the chunks it saves. */
    private static @Nullable Storage live;

    private boolean unsaved;
    private long nextSave;
    private VaultSave loaded = new VaultSave(List.of(), List.of(), List.of());
    private Vault vault;
    private DimensionDataStorage files;
    private @Nullable Path folder;
    private final Set<UUID> busy = new LinkedHashSet<>();

    private @Nullable MinecraftServer server;
    private @Nullable Journal journal;
    /** What the journal adds to the files of the drives when they are first read, and the entry of it that they include after that. */
    private Map<UUID, Map<ResKey, Long>> replayed = Map.of();
    private long replayedTo;
    private @Nullable NetDevice working;
    private final Supplier<Journal.Place> where = this::place;
    private final Map<ServerLevel, String> worlds = new IdentityHashMap<>();
    private long nextCheckpoint;
    /** The entry of the journal that the files on disk are known to include. Raised by the thread that writes them. */
    private volatile long durable;

    @Override protected Supplier<DataResult<Tag>> frozen(DynamicOps<Tag> ops) {
        VaultSave now = vault.save(false);
        return () -> SAVE.encodeStart(ops, now);
    }

    private Storage() {}
    private Storage(VaultSave save) { loaded = save; }

    static Storage of(MinecraftServer server) {
        DimensionDataStorage files = server.overworld().getDataStorage();
        Path folder = Saves.folder(server);
        Storage s = FILE.of(files, folder);
        if (s.vault == null) {
            s.files = files;
            s.folder = folder;
            s.server = server;
            s.open(savedAt(server), server.registryAccess().createSerializationContext(NbtOps.INSTANCE), true);
            release();
            live = s;
        }
        return s;
    }
    /** The drives saved in a world's data folder. */
    public static Storage of(DimensionDataStorage files) { return of(files, null); }
    /** @param folder where the files lie, so that one that cannot be read is copied before anything else happens */
    public static Storage of(DimensionDataStorage files, @Nullable Path folder) { return of(files, folder, place -> Long.MAX_VALUE); }
    /**
     * The drives as a server would find them that starts from these files. Nothing is written.
     *
     * @param savedAt for a chunk, the time in the copy of it that is on disk, as {@link #savedAt} tells it
     */
    public static Storage of(DimensionDataStorage files, @Nullable Path folder, ToLongFunction<Journal.Place> savedAt) {
        Storage s = FILE.of(files, folder);
        s.files = files;
        s.folder = folder;
        if (s.vault == null) s.open(savedAt, NbtOps.INSTANCE, false);
        return s;
    }

    /** Reads from the region files when each chunk of a world was last saved. A chunk of a world that is not there counts as saved whenever the journal says so. */
    public static ToLongFunction<Journal.Place> savedAt(MinecraftServer server) {
        return place -> {
            ResourceLocation world = ResourceLocation.tryParse(place.world());
            ServerLevel level = world == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, world));
            if (level == null) return Long.MAX_VALUE;
            try {
                return level.getChunkSource().chunkMap.read(new ChunkPos(place.x(), place.z())).join().map(chunk -> chunk.contains("LastUpdate") ? chunk.getLong("LastUpdate") : Long.MIN_VALUE).orElse(Long.MIN_VALUE);
            } catch (RuntimeException e) {
                Siliconics.LOG.warn("Could not read when chunk {} {} of {} was saved, so the journal is taken at its word", place.x(), place.z(), place.world(), e);
                return Long.MAX_VALUE;
            }
        };
    }

    static void register() {
        dev.siliconics.Hooks.CHUNK_SAVED.add((level, chunk) -> { if (live != null && live.server == level.getServer()) live.saved(level, chunk); });
        dev.siliconics.Hooks.SERVER_STOPPED.add(server -> { if (live != null && live.server == server) release(); });
    }

    /** Lets go of the journal of a server that is over, so that its file can be removed with the world. */
    private static void release() {
        Storage before = live;
        live = null;
        if (before == null || before.journal == null) return;
        try {
            before.journal.close();
        } catch (IOException e) {
            Siliconics.LOG.warn("Could not close the storage journal", e);
        }
        before.vault.journal(null);
        before.journal = null;
    }

    /** Beside the files of the drives, which this version of the game keeps in one folder with those of all other mods. */
    private Path journalFolder() { return folder.resolve(Siliconics.ID + "_journal"); }

    private @Nullable Held file(UUID volume) { return Held.file(volume).find(files, folder); }

    /** A volume whose file was refused shows empty. The networks are off then, so nothing is put where it would not be saved. */
    private Map<ResKey, Long> held(UUID volume) {
        Held h = file(volume);
        Map<ResKey, Long> changes = replayed.get(volume);
        if (changes == null) return h == null ? Map.of() : h.counts;
        if (h == null) h = Held.file(volume).of(files, folder);
        if (h.refused()) return h.counts;
        for (var e : changes.entrySet()) {
            long n = h.counts.getOrDefault(e.getKey(), 0L) + e.getValue();
            if (n > 0) h.counts.put(e.getKey(), n);
            else h.counts.remove(e.getKey());
        }
        h.journal = replayedTo;
        h.setDirty();
        unsaved = true;
        return h.counts;
    }

    /**
     * Reads the journal and works out what it adds to the files of the drives. A server that was stopped in the
     * usual way saved everything, and then this finds nothing to do.
     */
    private void replay(ToLongFunction<Journal.Place> savedAt, DynamicOps<?> ops, boolean writes) {
        if (folder == null || refused()) return;
        try {
            journal = Journal.open(journalFolder(), SharedConstants.getCurrentVersion().getDataVersion().getVersion(), game -> key -> Keys.updated(key, (int) game, ops));
            Map<UUID, Map<ResKey, Long>> changes = journal.replay(id -> { Held h = file(id); return h == null ? 0 : h.journal; }, savedAt);
            long kinds = 0, items = 0, owed = 0;
            for (var volume : changes.entrySet()) {
                Held h = file(volume.getKey());
                for (var e : volume.getValue().entrySet()) {
                    // A drive cannot owe. This happens when what a chest gave was passed on to a chunk that was saved later.
                    long missing = -(e.getValue() + (h == null ? 0 : h.counts.getOrDefault(e.getKey(), 0L)));
                    if (missing > 0) {
                        e.setValue(e.getValue() + missing);
                        owed += missing;
                    }
                    kinds++;
                    items += Math.abs(e.getValue());
                }
            }
            long top = 0;
            for (DriveSave d : loaded.drives()) { Held h = file(d.id()); if (h != null) top = Math.max(top, h.journal); }
            for (ArraySave a : loaded.arrays()) { Held h = file(a.id()); if (h != null) top = Math.max(top, h.journal); }
            for (WreckSave w : loaded.wrecks()) { Held h = file(w.id()); if (h != null) top = Math.max(top, h.journal); }
            journal.atLeast(top);
            if (writes && journal.unsettled()) journal.settle(changes);
            replayed = changes;
            replayedTo = journal.seq();
            if (writes && kinds > 0) {
                Siliconics.LOG.warn("The server was stopped without saving. {} items of {} kinds on {} drives were set to match the chunks that were saved.", items, kinds, changes.size());
                if (owed > 0) Siliconics.LOG.warn("{} items had gone on from a drive to a chunk that was saved, while the chunk they came from was not. They are there twice now.", owed);
            }
        } catch (IOException | RuntimeException e) {
            Siliconics.LOG.error("Could not read the storage journal. Drives are as their own files have them.", e);
            replayed = Map.of();
            if (writes) lose();
        }
        if (!writes) journal = null;
    }

    /** Gives the journal up after an error, and removes it: a journal with a hole would set drives wrong at the next start. */
    private void lose() {
        Journal lost = journal;
        journal = null;
        replayed = Map.of();
        if (vault != null) vault.journal(null);
        if (lost == null) return;
        try {
            lost.discard();
        } catch (IOException | RuntimeException e) {
            Siliconics.LOG.error("Could not remove the storage journal in {}. Remove that folder before the next start.", journalFolder(), e);
        }
    }

    private void open(ToLongFunction<Journal.Place> savedAt, DynamicOps<?> ops, boolean writes) {
        replay(savedAt, ops, writes);
        List<DriveSave> drives = new ArrayList<>();
        for (DriveSave d : loaded.drives()) drives.add(new DriveSave(d.id(), d.spec(), d.wear(), d.failed(), d.cold(), d.member(), d.host(), d.lastHost(), d.spareFor(), d.wreck(), held(d.id())));
        List<ArraySave> arrays = new ArrayList<>();
        for (ArraySave a : loaded.arrays()) arrays.add(new ArraySave(a.id(), a.level(), a.generation(), a.slots(), a.spares(), a.host(), a.lastHost(), held(a.id())));
        List<WreckSave> wrecks = new ArrayList<>();
        for (WreckSave w : loaded.wrecks()) wrecks.add(new WreckSave(w.id(), w.volume(), w.host(), w.owed(), held(w.id())));
        vault = Vault.load(new VaultSave(drives, arrays, wrecks), Balance.storage());
        loaded = null;
        replayed = Map.of();
        vault.journal(journal);
    }

    /** Call {@link #setDirty} after changing anything here other than by moving items. */
    public Vault vault() { return vault; }

    /** The name under which a machine mounts its drives. */
    public static UUID host(NetDevice d) { return new UUID(0x53696C69636F6EL, d.id()); }

    /** The drives and arrays whose contents changed since the last call, for the noise of their disks. */
    public Set<UUID> drainBusy() {
        if (busy.isEmpty()) return Set.of();
        Set<UUID> out = new LinkedHashSet<>(busy);
        busy.clear();
        return out;
    }

    void join(NetDevice d, StorageIndex index) { vault.join(host(d), index); }
    void leave(NetDevice d) { vault.leave(host(d)); }

    /** The loose drives and arrays in a machine, ready to return from {@link NetDevice#mounts}. */
    public List<Mount> mounts(NetDevice d, int priority, int take, Predicate<ResKey> filter, int vlan) {
        List<Mount> out = new ArrayList<>();
        for (Store s : vault.stores(host(d))) out.add(new Mount(d, s, priority, take, filter, vlan, true));
        return out;
    }

    /** Says which device is at work, so that what it moves is written down with the chunk it moves to or from. Null when it is done. */
    @Nullable NetDevice working() { return working; }
    void working(@Nullable NetDevice device) {
        working = device;
        if (journal != null) journal.at(device == null || !JOURNAL.get() ? null : where);
    }

    private String world(ServerLevel level) { return worlds.computeIfAbsent(level, l -> l.dimension().location().toString()); }

    /** The chunk that holds the other half of what the device at work moves. Asked only when it moves something. */
    private Journal.Place place() {
        ServerLevel level = working.level();
        BlockPos at = working.touches();
        if (!level.isLoaded(at)) at = working.host.getBlockPos();
        ChunkPos chunk = new ChunkPos(at);
        // Whatever the block does with the news, this chunk must be saved again, or the journal would wait for it for ever.
        LevelChunk loaded = level.getChunkSource().getChunkNow(chunk.x, chunk.z);
        if (loaded != null) loaded.setUnsaved(true);
        return new Journal.Place(world(level), chunk.x, chunk.z);
    }

    /** A chunk is being saved. The note of it is in the journal before the chunk can be on disk. */
    private void saved(ServerLevel level, ChunkPos chunk) {
        if (journal == null || !journal.waiting() && !journal.pending()) return;
        if (journal.pending()) sync();
        try {
            if (journal != null) journal.saved(new Journal.Place(world(level), chunk.x, chunk.z), level.getGameTime());
        } catch (IOException | RuntimeException e) {
            Siliconics.LOG.error("Could not write the storage journal. It is off until the next start, and a kill may again cost the moves of the last seconds.", e);
            lose();
        }
    }

    /** Writes the moves of this tick to the journal and takes what changed to the saved data of each drive. */
    private void sync() {
        if (journal != null && journal.pending()) {
            try {
                journal.cut();
            } catch (IOException | RuntimeException e) {
                Siliconics.LOG.error("Could not write the storage journal. It is off until the next start, and a kill may again cost the moves of the last seconds.", e);
                lose();
            }
        }
        // Contents go to their own saved data at once, so a save at any moment writes the state of the same tick as the chunks.
        for (var e : vault.drainChanged().entrySet()) {
            Held h = Held.file(e.getKey()).of(files, folder);
            e.getValue().forEach((key, count) -> { if (count == 0) h.counts.remove(key); else h.counts.put(key, count); });
            if (journal != null) h.journal = journal.seq();
            h.setDirty();
            setDirty();
            unsaved = true;
            busy.add(e.getKey());
        }
    }

    /** Runs after the networks of a tick, so that nothing they moved waits for the next one. */
    void tick(long now) {
        sync();
        if (journal != null && now >= nextCheckpoint) {
            nextCheckpoint = now + CHECKPOINT;
            for (Journal.Place p : List.copyOf(journal.waitingPlaces())) {
                ResourceLocation world = ResourceLocation.tryParse(p.world());
                if (world == null || server.getLevel(ResourceKey.create(Registries.DIMENSION, world)) == null) journal.forget(p);
            }
            try {
                journal.checkpoint(durable);
            } catch (IOException | RuntimeException e) {
                Siliconics.LOG.error("Could not tidy the storage journal. It is off until the next start, and a kill may again cost the moves of the last seconds.", e);
                lose();
            }
        }
        // The game writes changed chunks every ten seconds and all other data only every five minutes. A server killed in
        // between would come back with chests from after a move and drives from before it. The journal covers the moves of
        // devices in those seconds, and this covers the rest.
        boolean owes = journal != null && journal.busy() && durable < journal.seq();
        if ((unsaved || owes) && now >= nextSave) {
            unsaved = false;
            nextSave = now + 20L * SAVE_SECONDS.get();
            long includes = journal == null ? 0 : journal.seq();
            files.save();
            Platform.GET.afterSaves(() -> durable = includes);
        }
    }
}
