package dev.siliconics.mc;

import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.nbt.NBTTagCompound;
import org.jspecify.annotations.Nullable;

/** Something kept with a world. */
public abstract class SavedData {
    private boolean dirty;
    public abstract NBTTagCompound save(NBTTagCompound tag, HolderLookup.Provider registries);
    public void setDirty() { setDirty(true); }
    public void setDirty(boolean dirty) { this.dirty = dirty; }
    public boolean isDirty() { return dirty; }
    public record Factory<T extends SavedData>(Supplier<T> fresh, BiFunction<NBTTagCompound, HolderLookup.Provider, T> read, @Nullable Object unused) {}
}
