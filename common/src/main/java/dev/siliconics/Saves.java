package dev.siliconics;

import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NbtIo;
import dev.siliconics.mc.Lookups;
import net.minecraft.resources.RegistryOps;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.DimensionDataStorage;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * How the mod writes what it keeps with a world, and reads it back. Every file and every block entity says which format
 * it has and which version of the game wrote it. A file that cannot be read is copied, left as it is and never written
 * again, because the game would otherwise start it empty and save that over what the player had.
 */
public final class Saves {
    private Saves() {}

    /** The format of what block entities save. Count it up when a block entity must read an older save in another way. */
    public static final int BLOCK_FORMAT = 1;
    private static final String FORMAT = "format", GAME = "game", BODY = "body";

    /** What is being read on this thread: the game that wrote it, and where to note entries that are left out. */
    private record Reading(int game, @Nullable List<String> skipped) {}
    private static final ThreadLocal<Reading> READING = new ThreadLocal<>();
    private static final Set<DimensionDataStorage> HALTED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final Set<BlockEntityType<?>> NEWER = ConcurrentHashMap.newKeySet();

    /** Turns the saved form of one format into that of the next. */
    public interface Step { <T> Dynamic<T> apply(Dynamic<T> body); }

    /** Saved data of the mod. Once its file was refused it is never marked as changed, so the game does not write it. */
    public abstract static class Data extends SavedData {
        private @Nullable String refusal;
        private List<String> skipped = List.of();
        private boolean read, settled;
        private @Nullable File<?> file;

        /** Whether the file could not be read. What is here is then empty and must not be used as the state of the world. */
        public final boolean refused() { return refusal != null; }

        @Override public void setDirty(boolean dirty) { if (refusal == null) super.setDirty(dirty); }

        @Override public final CompoundTag save(CompoundTag tag) {
            if (file == null) throw new IllegalStateException("Saved data written before it was given its file");
            return file.write(this, tag, file.registries);
        }

        /**
         * The game writes straight over the old file on this version, so a crash in the middle would leave neither. This writes
         * beside it and moves the new one over it, as newer versions do.
         */
        @Override public void save(java.io.File target) {
            if (!isDirty()) return;
            CompoundTag root = new CompoundTag();
            root.put("data", save(new CompoundTag()));
            NbtUtils.addCurrentDataVersion(root);
            java.io.File beside = new java.io.File(target.getParentFile(), target.getName() + ".tmp");
            try {
                NbtIo.writeCompressed(root, beside);
                try {
                    Files.move(beside.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(beside.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                }
                super.setDirty(false);
            } catch (IOException e) {
                Siliconics.LOG.error("Could not write {}; it is tried again at the next save", target, e);
            }
        }

        private void refuse(String why) {
            super.setDirty(false);
            refusal = why;
        }
    }

    private static int currentGame() { return SharedConstants.getCurrentVersion().getDataVersion().getVersion(); }

    /** The data version of the game that wrote what is being read now. Outside a read it is this game. */
    public static int game() {
        Reading r = READING.get();
        return r == null ? currentGame() : r.game;
    }

    /** Notes that an entry was left out while reading. A file keeps a copy of itself when this happens. */
    public static void skipped(String what) {
        Reading r = READING.get();
        if (r != null && r.skipped != null) r.skipped.add(what);
        else Siliconics.LOG.warn("Left out a saved entry that could not be read: {}", what);
    }

    /** Whether a file that the networks of this world rest on was refused. They then stay off, so that nothing is built on an empty state. */
    public static boolean halted(MinecraftServer server) { return !HALTED.isEmpty() && halted(server.overworld().getDataStorage()); }
    public static boolean halted(DimensionDataStorage files) { return HALTED.contains(files); }

    /** Where the game keeps the saved data of a world. */
    public static Path folder(MinecraftServer server) {
        return DimensionType.getStorageFolder(server.overworld().dimension(), server.getWorldPath(LevelResource.ROOT)).resolve("data");
    }

    /**
     * A file of the mod. Each step turns one format into the next, so the format of a file is the number of steps plus
     * one. A file from before formats were counted has format 0, which reads as format 1.
     */
    public static <T extends Data> File<T> file(String name, Supplier<T> fresh, Codec<T> codec, Step... steps) {
        return new File<>(Siliconics.id(name), fresh, codec, steps);
    }

    /**
     * A list that leaves out what it cannot read and says so. Use it where one entry with a name this version does not
     * know must not cost the rest of the file. Not for lists whose places matter.
     */
    public static <E> Codec<List<E>> list(Codec<E> codec) {
        Codec<List<E>> strict = codec.listOf();
        return new Codec<>() {
            @Override public <T> DataResult<T> encode(List<E> input, DynamicOps<T> ops, T prefix) { return strict.encode(input, ops, prefix); }
            @Override public <T> DataResult<Pair<List<E>, T>> decode(DynamicOps<T> ops, T input) {
                return ops.getStream(input).map(entries -> {
                    List<E> out = new ArrayList<>();
                    entries.forEach(entry -> {
                        DataResult<E> read;
                        try {
                            read = codec.parse(ops, entry);
                        } catch (RuntimeException e) {
                            read = DataResult.error(e::toString);
                        }
                        if (read.result().isPresent()) out.add(read.getOrThrow(false, e -> {}));
                        else skipped(read.error().map(DataResult.PartialResult::message).orElse("unreadable") + " in " + entry);
                    });
                    return Pair.of(List.copyOf(out), ops.empty());
                });
            }
        };
    }

    // ------------------------------------------------------------------ block entities
    /** Call first when a block entity saves. */
    public static void write(ValueOutput out) {
        out.putInt(FORMAT, BLOCK_FORMAT);
        out.putInt(GAME, currentGame());
    }

    /**
     * Wrap what a block entity reads in this. Keys of items that an older game saved are then brought up to date, and a
     * block from a newer version of the mod is reported once for its kind. It is still read as well as this version can,
     * because a block entity that fails to load is removed by the game with all it holds.
     */
    public static void read(ValueInput in, BlockEntity block, Runnable load) {
        int format = in.getIntOr(FORMAT, 0);
        if (format > BLOCK_FORMAT && NEWER.add(block.getType())) {
            Siliconics.LOG.error("{} at {} was saved by a newer version of Siliconics (format {}, this version reads up to {}). It may have lost settings.",
                    BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(block.getType()), block.getBlockPos(), format, BLOCK_FORMAT);
        }
        Reading before = READING.get();
        READING.set(new Reading(in.getIntOr(GAME, currentGame()), null));
        try {
            load.run();
        } finally {
            if (before == null) READING.remove(); else READING.set(before);
        }
    }

    // ------------------------------------------------------------------ files
    public static final class File<T extends Data> {
        private final ResourceLocation id;
        private final Supplier<T> fresh;
        private final Codec<T> codec;
        private final Step[] steps;
        private final Versioned versioned;
        /** Those of the server that asked last, which is the one that saves. */
        private HolderLookup.Provider registries;
        /** The name of the file in the data folder of the world. */
        private final String name;
        private boolean halts = true;

        private File(ResourceLocation id, Supplier<T> fresh, Codec<T> codec, Step[] steps) {
            this.id = id;
            this.fresh = fresh;
            this.codec = codec;
            this.steps = steps;
            name = id.getNamespace() + "_" + id.getPath().replace('/', '_');
            versioned = new Versioned();
        }

        private T own(T data) {
            ((Data) data).file = this;
            return data;
        }

        @SuppressWarnings("unchecked")
        private CompoundTag write(Data data, CompoundTag tag, HolderLookup.Provider registries) {
            Tag out = new Versioned().encodeStart(RegistryOps.create(NbtOps.INSTANCE, registries), (T) data).getOrThrow(false, e -> {});
            if (out instanceof CompoundTag c) tag.merge(c);
            return tag;
        }

        private int format() { return steps.length + 1; }

        /** For a file that nothing else rests on: when it is refused its own contents are missing, and the networks run on. */
        public File<T> aside() {
            halts = false;
            return this;
        }

        public T of(MinecraftServer server) {
            DimensionDataStorage files = server.overworld().getDataStorage();
            registries = server.registryAccess();
            T data = files.computeIfAbsent(tag -> own(versioned.parse(RegistryOps.create(NbtOps.INSTANCE, registries), tag).getOrThrow(false, e -> {})), () -> own(fresh.get()), name);
            if (!((Data) data).settled) settle(data, files, folder(server));
            return data;
        }

        /** @param folder where this storage keeps its files, or null if that is not known: a bad file is then not copied */
        public T of(DimensionDataStorage files, @Nullable Path folder) {
            // Read without a server: what is saved names only the game's own registries.
            if (registries == null) registries = Lookups.of(null);
            T data = files.computeIfAbsent(tag -> own(versioned.parse(RegistryOps.create(NbtOps.INSTANCE, registries), tag).getOrThrow(false, e -> {})), () -> own(fresh.get()), name);
            settle(data, files, folder);
            return data;
        }

        /** The data if there is a file for it. */
        public @Nullable T find(DimensionDataStorage files, @Nullable Path folder) {
            if (registries == null) registries = Lookups.of(null);
            T data = files.get(tag -> own(versioned.parse(RegistryOps.create(NbtOps.INSTANCE, registries), tag).getOrThrow(false, e -> {})), name);
            if (data != null) settle(data, files, folder);
            return data;
        }

        /** Runs once for each load, on the thread that loaded and before anything can be saved. */
        private void settle(Data data, DimensionDataStorage files, @Nullable Path folder) {
            if (data.settled) return;
            data.settled = true;
            Path file = folder == null ? null : folder.resolve(name + ".dat");
            // The game makes a new one when it cannot open a file at all, and would write that over the file.
            if (!data.read && file != null && Files.exists(file)) data.refuse("it is damaged and cannot be opened");
            if (data.refusal == null && data.skipped.isEmpty()) return;
            Path copy = file == null ? null : keep(file);
            String kept = copy == null ? "No copy was made." : "A copy is kept as " + copy.getFileName() + ".";
            if (data.refusal != null) {
                if (halts) HALTED.add(files);
                Siliconics.LOG.error("Could not read the saved data {}: {}. The file is left as it is and will not be written. {} {}", id, data.refusal, kept,
                        halts ? "Siliconics networks in this world stay off until the file is repaired or removed."
                                : "What it held is missing, and nothing new is kept in its place, until the file is repaired or removed.");
            } else {
                Siliconics.LOG.error("{} entries of the saved data {} could not be read and were left out. {} The first: {}",
                        data.skipped.size(), id, kept, data.skipped.get(0));
            }
        }

        /** The form in the file: the format, the version of the game, and the data itself. */
        private final class Versioned implements Codec<T> {
            @Override public <O> DataResult<O> encode(T input, DynamicOps<O> ops, O prefix) {
                return codec.encodeStart(ops, input).flatMap(body -> ops.mapBuilder()
                        .add(FORMAT, ops.createInt(format())).add(GAME, ops.createInt(currentGame())).add(BODY, body).build(prefix));
            }

            @Override public <O> DataResult<Pair<T, O>> decode(DynamicOps<O> ops, O input) {
                Dynamic<O> in = new Dynamic<>(ops, input);
                Optional<Dynamic<O>> wrapped = in.get(BODY).result();
                // A file from before formats were counted holds the data itself, written by the only game there was then.
                int from = wrapped.isPresent() ? in.get(FORMAT).asInt(0) : 0;
                Dynamic<O> body = from > 0 ? wrapped.get() : in;
                List<String> skipped = new ArrayList<>();
                T value = null;
                String refusal = null;
                Reading before = READING.get();
                READING.set(new Reading(from > 0 ? in.get(GAME).asInt(currentGame()) : currentGame(), skipped));
                try {
                    if (from > format()) {
                        refusal = "it has format " + from + " of a newer version of Siliconics, and this version reads up to " + format();
                    } else {
                        for (int f = Math.max(from, 1); f < format(); f++) body = steps[f - 1].apply(body);
                        DataResult<T> read = codec.parse(body);
                        if (read.result().isPresent()) value = read.getOrThrow(false, e -> {});
                        else refusal = read.error().map(DataResult.PartialResult::message).orElse("unreadable");
                    }
                } catch (RuntimeException e) {
                    refusal = e.toString();
                } finally {
                    if (before == null) READING.remove(); else READING.set(before);
                }
                if (value == null) {
                    value = fresh.get();
                    ((Data) value).refuse(refusal == null ? "unreadable" : refusal);
                }
                Data data = value;
                data.read = true;
                data.skipped = skipped;
                return DataResult.success(Pair.of(value, ops.empty()));
            }
        }
    }

    /** Copies a file beside itself. An older copy with other contents is kept too. */
    private static @Nullable Path keep(Path file) {
        try {
            for (int n = 1; ; n++) {
                Path copy = file.resolveSibling(file.getFileName() + ".broken" + (n == 1 ? "" : n));
                if (!Files.exists(copy)) return Files.copy(file, copy);
                if (Files.mismatch(file, copy) < 0) return copy;
            }
        } catch (IOException e) {
            Siliconics.LOG.error("Could not copy {}", file, e);
            return null;
        }
    }
}
