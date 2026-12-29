package dev.siliconics.mc;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import org.jspecify.annotations.Nullable;

/**
 * The saved files of a world. The game makes its own objects for them by their class, so each file is held by a {@link Kept} that keeps
 * the tag until somebody says what it is.
 */
public final class DimensionDataStorage {
    private static final Map<MapStorage, DimensionDataStorage> KNOWN = Collections.synchronizedMap(new WeakHashMap<>());
    private final MapStorage files;
    public DimensionDataStorage(MapStorage files) { this.files = files; }
    static DimensionDataStorage of(WorldServer level) { return KNOWN.computeIfAbsent(Objects.requireNonNull(level.getMapStorage()), DimensionDataStorage::new); }

    /** For the game only. */
    public static final class Kept extends WorldSavedData {
        private @Nullable NBTTagCompound raw;
        private @Nullable SavedData data;
        public Kept(String name) { super(name); }
        @Override public void readFromNBT(NBTTagCompound tag) { raw = tag; }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) { return data == null ? raw == null ? tag : raw : data.save(tag, RegistryAccess.GAME); }
        @Override public boolean isDirty() { return data != null && data.isDirty(); }
        @Override public void setDirty(boolean dirty) { if (data != null) data.setDirty(dirty); }
    }

    private @Nullable Kept kept(String name) { return files.getOrLoadData(Kept.class, name) instanceof Kept k ? k : null; }
    @SuppressWarnings("unchecked")
    public <T extends SavedData> @Nullable T get(SavedData.Factory<T> type, String name) {
        Kept k = kept(name);
        if (k == null) return null;
        if (k.data == null) {
            k.data = k.raw == null ? type.fresh().get() : type.read().apply(k.raw, RegistryAccess.GAME);
            k.raw = null;
        }
        return (T) k.data;
    }
    public <T extends SavedData> T computeIfAbsent(SavedData.Factory<T> type, String name) {
        T known = get(type, name);
        if (known != null) return known;
        Kept k = new Kept(name);
        T made = type.fresh().get();
        k.data = made;
        files.setData(name, k);
        return made;
    }
    public void save() { files.saveAllData(); }
}
