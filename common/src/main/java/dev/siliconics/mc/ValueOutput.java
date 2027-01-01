package dev.siliconics.mc;

import net.minecraft.resources.RegistryOps;
import dev.siliconics.core.Seq;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/** Writes saved values into a compound tag, with the registries at hand for codecs that need them. */
public class ValueOutput {
    private static final Logger LOG = LogUtils.getLogger();
    private final CompoundTag tag;
    private final HolderLookup.Provider registries;
    private final DynamicOps<Tag> ops;

    ValueOutput(CompoundTag tag, HolderLookup.Provider registries) {
        this.tag = tag;
        this.registries = registries;
        this.ops = RegistryOps.create(NbtOps.INSTANCE, registries);
    }

    /** Writes into {@code tag} itself. */
    public static ValueOutput of(CompoundTag tag, HolderLookup.Provider registries) { return new ValueOutput(tag, registries); }

    /** The tag underneath, for game methods on 1.21.1 that still take one. */
    public CompoundTag tag() { return tag; }
    public HolderLookup.Provider registries() { return registries; }

    public <T> void store(String name, Codec<T> codec, T value) {
        codec.encodeStart(ops, value).resultOrPartial(error -> LOG.warn("Could not save {}: {}", name, error)).ifPresent(t -> tag.put(name, t));
    }
    public <T> void storeNullable(String name, Codec<T> codec, @Nullable T value) { if (value != null) store(name, codec, value); }

    public void putBoolean(String name, boolean value) { tag.putBoolean(name, value); }
    public void putByte(String name, byte value) { tag.putByte(name, value); }
    public void putShort(String name, short value) { tag.putShort(name, value); }
    public void putInt(String name, int value) { tag.putInt(name, value); }
    public void putLong(String name, long value) { tag.putLong(name, value); }
    public void putFloat(String name, float value) { tag.putFloat(name, value); }
    public void putDouble(String name, double value) { tag.putDouble(name, value); }
    public void putString(String name, String value) { tag.putString(name, value); }
    public void putIntArray(String name, int[] value) { tag.putIntArray(name, value); }

    public ValueOutput child(String name) {
        CompoundTag child = new CompoundTag();
        tag.put(name, child);
        return new ValueOutput(child, registries);
    }

    public ValueOutputList childrenList(String name) {
        ListTag list = new ListTag();
        tag.put(name, list);
        return new ValueOutputList(list);
    }

    public <T> TypedOutputList<T> list(String name, Codec<T> codec) {
        ListTag list = new ListTag();
        tag.put(name, list);
        return new TypedOutputList<>(name, list, codec);
    }

    public void discard(String name) { tag.remove(name); }
    public boolean isEmpty() { return tag.isEmpty(); }

    public final class TypedOutputList<T> {
        private final String name;
        private final ListTag list;
        private final Codec<T> codec;
        TypedOutputList(String name, ListTag list, Codec<T> codec) { this.name = name; this.list = list; this.codec = codec; }
        public void add(T value) { codec.encodeStart(ops, value).resultOrPartial(error -> LOG.warn("Could not save in {}: {}", name, error)).ifPresent(list::add); }
        public boolean isEmpty() { return list.isEmpty(); }
    }

    public final class ValueOutputList {
        private final ListTag list;
        ValueOutputList(ListTag list) { this.list = list; }
        public ValueOutput addChild() {
            CompoundTag child = new CompoundTag();
            list.add(child);
            return new ValueOutput(child, registries);
        }
        public void discardLast() { Seq.removeLast(list); }
        public boolean isEmpty() { return list.isEmpty(); }
    }
}
