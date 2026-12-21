package dev.siliconics.network;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Config;
import dev.siliconics.Saves;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.core.storage.DriveSpec;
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
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.jspecify.annotations.Nullable;

/**
 * Saves the drives and arrays of a world. What each one holds has its own file, so a save writes only those that changed.
 * Machines are known here by the id of their device.
 */
public final class Storage extends Saves.Data {
    private static final class Held extends Saves.Data {
        Map<ResKey, Long> counts = new HashMap<>();
        static final Codec<Held> CODEC = GraphCodecs.AMOUNTS.xmap(m -> { Held h = new Held(); h.counts = new HashMap<>(m); return h; }, h -> h.counts);
        static Saves.File<Held> file(UUID volume) { return Saves.file("volume/" + volume, Held::new, CODEC); }
    }

    private static final Codec<DriveSpec> SPEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("id").forGetter(DriveSpec::id), Codec.LONG.fieldOf("kb").forGetter(DriveSpec::capacityKb), Codec.LONG.fieldOf("ops").forGetter(DriveSpec::opsPerTick),
            Codec.DOUBLE.fieldOf("endurance").forGetter(DriveSpec::endurance), GraphCodecs.names(Wear.class).fieldOf("wear").forGetter(DriveSpec::wear),
            Codec.BOOL.optionalFieldOf("cold", false).forGetter(DriveSpec::needsCold)).apply(i, DriveSpec::new));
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

    private boolean unsaved;
    private long nextSave;
    private VaultSave loaded = new VaultSave(List.of(), List.of(), List.of());
    private Vault vault;
    private DimensionDataStorage files;
    private @Nullable Path folder;
    private final Set<UUID> busy = new LinkedHashSet<>();

    private Storage() {}
    private Storage(VaultSave save) { loaded = save; }

    static Storage of(MinecraftServer server) { return of(server.overworld().getDataStorage(), Saves.folder(server)); }
    /** The drives saved in a world's data folder. */
    public static Storage of(DimensionDataStorage files) { return of(files, null); }
    /** @param folder where the files lie, so that one that cannot be read is copied before anything else happens */
    public static Storage of(DimensionDataStorage files, @Nullable Path folder) {
        Storage s = FILE.of(files, folder);
        s.files = files;
        s.folder = folder;
        if (s.vault == null) s.open();
        return s;
    }

    /** A volume whose file was refused shows empty. The networks are off then, so nothing is put where it would not be saved. */
    private Map<ResKey, Long> held(UUID volume) {
        Held h = Held.file(volume).find(files, folder);
        return h == null ? Map.of() : h.counts;
    }

    private void open() {
        List<DriveSave> drives = new ArrayList<>();
        for (DriveSave d : loaded.drives()) drives.add(new DriveSave(d.id(), d.spec(), d.wear(), d.failed(), d.cold(), d.member(), d.host(), d.lastHost(), d.spareFor(), d.wreck(), held(d.id())));
        List<ArraySave> arrays = new ArrayList<>();
        for (ArraySave a : loaded.arrays()) arrays.add(new ArraySave(a.id(), a.level(), a.generation(), a.slots(), a.spares(), a.host(), a.lastHost(), held(a.id())));
        List<WreckSave> wrecks = new ArrayList<>();
        for (WreckSave w : loaded.wrecks()) wrecks.add(new WreckSave(w.id(), w.volume(), w.host(), w.owed(), held(w.id())));
        vault = Vault.load(new VaultSave(drives, arrays, wrecks), Balance.storage());
        loaded = null;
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

    void tick(long now) {
        // Contents go to their own saved data at once, so a save at any moment writes the state of the same tick as the chunks.
        for (var e : vault.drainChanged().entrySet()) {
            Held h = Held.file(e.getKey()).of(files, folder);
            e.getValue().forEach((key, count) -> { if (count == 0) h.counts.remove(key); else h.counts.put(key, count); });
            h.setDirty();
            setDirty();
            unsaved = true;
            busy.add(e.getKey());
        }
        // The game writes changed chunks every ten seconds and all other data only every five minutes. A server killed in
        // between would come back with chests from after a move and drives from before it.
        if (unsaved && now >= nextSave) {
            unsaved = false;
            nextSave = now + 20L * SAVE_SECONDS.get();
            files.save();
        }
    }
}
