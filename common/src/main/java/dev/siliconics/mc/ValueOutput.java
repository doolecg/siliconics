package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

/** Writes saved values into a compound tag, with the registries at hand for codecs that need them. */
public class ValueOutput {
    private static final Logger LOG = LogUtils.getLogger();
    private final NBTTagCompound tag;
    private final HolderLookup.Provider registries;
    private final DynamicOps<NBTBase> ops;

    ValueOutput(NBTTagCompound tag, HolderLookup.Provider registries) {
        this.tag = tag;
        this.registries = registries;
        this.ops = registries.createSerializationContext(NbtOps.INSTANCE);
    }

    /** Writes into {@code tag} itself. */
    public static ValueOutput of(NBTTagCompound tag, HolderLookup.Provider registries) { return new ValueOutput(tag, registries); }

    /** The tag underneath, for game methods that take one. */
    public NBTTagCompound tag() { return tag; }
    public HolderLookup.Provider registries() { return registries; }

    public <T> void store(String name, Codec<T> codec, T value) {
        codec.encodeStart(ops, value).resultOrPartial(error -> LOG.warn("Could not save {}: {}", name, error)).ifPresent(t -> tag.setTag(name, t));
    }
    public <T> void storeNullable(String name, Codec<T> codec, @Nullable T value) { if (value != null) store(name, codec, value); }

    public void putBoolean(String name, boolean value) { tag.setBoolean(name, value); }
    public void putByte(String name, byte value) { tag.setByte(name, value); }
    public void putShort(String name, short value) { tag.setShort(name, value); }
    public void putInt(String name, int value) { tag.setInteger(name, value); }
    public void putLong(String name, long value) { tag.setLong(name, value); }
    public void putFloat(String name, float value) { tag.setFloat(name, value); }
    public void putDouble(String name, double value) { tag.setDouble(name, value); }
    public void putString(String name, String value) { tag.setString(name, value); }
    public void putIntArray(String name, int[] value) { tag.setIntArray(name, value); }

    public ValueOutput child(String name) {
        NBTTagCompound child = new NBTTagCompound();
        tag.setTag(name, child);
        return new ValueOutput(child, registries);
    }

    public ValueOutputList childrenList(String name) {
        NBTTagList list = new NBTTagList();
        tag.setTag(name, list);
        return new ValueOutputList(list);
    }

    public <T> TypedOutputList<T> list(String name, Codec<T> codec) {
        NBTTagList list = new NBTTagList();
        tag.setTag(name, list);
        return new TypedOutputList<>(name, list, codec);
    }

    public void discard(String name) { tag.removeTag(name); }
    public boolean isEmpty() { return tag.isEmpty(); }

    public final class TypedOutputList<T> {
        private final String name;
        private final NBTTagList list;
        private final Codec<T> codec;
        TypedOutputList(String name, NBTTagList list, Codec<T> codec) { this.name = name; this.list = list; this.codec = codec; }
        public void add(T value) { codec.encodeStart(ops, value).resultOrPartial(error -> LOG.warn("Could not save in {}: {}", name, error)).ifPresent(list::appendTag); }
        public boolean isEmpty() { return list.isEmpty(); }
    }

    public final class ValueOutputList {
        private final NBTTagList list;
        ValueOutputList(NBTTagList list) { this.list = list; }
        public ValueOutput addChild() {
            NBTTagCompound child = new NBTTagCompound();
            list.appendTag(child);
            return new ValueOutput(child, registries);
        }
        public void discardLast() { list.removeTag(list.tagCount() - 1); }
        public boolean isEmpty() { return list.isEmpty(); }
    }
}
