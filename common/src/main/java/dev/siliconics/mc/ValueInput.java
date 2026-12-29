package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTPrimitive;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraftforge.common.util.Constants;
import org.apache.logging.log4j.Logger;

/** Reads saved values out of a compound tag, with the registries at hand for codecs that need them. Never throws on bad data. */
public final class ValueInput {
    private static final Logger LOG = LogUtils.getLogger();
    private final NBTTagCompound tag;
    private final HolderLookup.Provider registries;
    private final DynamicOps<NBTBase> ops;

    ValueInput(NBTTagCompound tag, HolderLookup.Provider registries) {
        this.tag = tag;
        this.registries = registries;
        this.ops = registries.createSerializationContext(NbtOps.INSTANCE);
    }

    public static ValueInput of(NBTTagCompound tag, HolderLookup.Provider registries) { return new ValueInput(tag, registries); }

    /** The tag underneath, for game methods that take one. */
    public NBTTagCompound tag() { return tag; }
    public HolderLookup.Provider registries() { return registries; }

    public <T> Optional<T> read(String name, Codec<T> codec) {
        NBTBase value = tag.getTag(name);
        if (value == null) return Optional.empty();
        return codec.parse(ops, value).resultOrPartial(error -> LOG.warn("Skipped saved value {}: {}", name, error));
    }

    public Optional<ValueInput> child(String name) {
        return tag.hasKey(name, Constants.NBT.TAG_COMPOUND) ? Optional.of(new ValueInput(tag.getCompoundTag(name), registries)) : Optional.empty();
    }
    public ValueInput childOrEmpty(String name) { return child(name).orElseGet(() -> new ValueInput(new NBTTagCompound(), registries)); }

    public Optional<ValueInputList> childrenList(String name) {
        if (!tag.hasKey(name, Constants.NBT.TAG_LIST)) return Optional.empty();
        NBTTagList list = tag.getTagList(name, Constants.NBT.TAG_COMPOUND);
        List<ValueInput> out = new ArrayList<>(list.tagCount());
        for (int i = 0; i < list.tagCount(); i++) out.add(new ValueInput(list.getCompoundTagAt(i), registries));
        return Optional.of(new ValueInputList(out));
    }
    public ValueInputList childrenListOrEmpty(String name) { return childrenList(name).orElseGet(() -> new ValueInputList(List.of())); }

    public <T> Optional<TypedInputList<T>> list(String name, Codec<T> codec) {
        if (!(tag.getTag(name) instanceof NBTTagList list)) return Optional.empty();
        List<T> out = new ArrayList<>(list.tagCount());
        for (NBTBase t : list) codec.parse(ops, t).resultOrPartial(error -> LOG.warn("Skipped saved value in {}: {}", name, error)).ifPresent(out::add);
        return Optional.of(new TypedInputList<>(out));
    }
    public <T> TypedInputList<T> listOrEmpty(String name, Codec<T> codec) { return list(name, codec).orElseGet(() -> new TypedInputList<>(List.of())); }

    private Optional<NBTPrimitive> number(String name) { return tag.getTag(name) instanceof NBTPrimitive n ? Optional.of(n) : Optional.empty(); }

    public boolean getBooleanOr(String name, boolean or) { return number(name).map(n -> n.getByte() != 0).orElse(or); }
    public byte getByteOr(String name, byte or) { return number(name).map(NBTPrimitive::getByte).orElse(or); }
    public int getShortOr(String name, short or) { return number(name).map(NBTPrimitive::getShort).orElse(or); }
    public Optional<Integer> getInt(String name) { return number(name).map(NBTPrimitive::getInt); }
    public int getIntOr(String name, int or) { return getInt(name).orElse(or); }
    public Optional<Long> getLong(String name) { return number(name).map(NBTPrimitive::getLong); }
    public long getLongOr(String name, long or) { return getLong(name).orElse(or); }
    public float getFloatOr(String name, float or) { return number(name).map(NBTPrimitive::getFloat).orElse(or); }
    public double getDoubleOr(String name, double or) { return number(name).map(NBTPrimitive::getDouble).orElse(or); }
    public Optional<String> getString(String name) { return tag.hasKey(name, Constants.NBT.TAG_STRING) ? Optional.of(tag.getString(name)) : Optional.empty(); }
    public String getStringOr(String name, String or) { return getString(name).orElse(or); }
    public Optional<int[]> getIntArray(String name) { return tag.hasKey(name, Constants.NBT.TAG_INT_ARRAY) ? Optional.of(tag.getIntArray(name)) : Optional.empty(); }
    public HolderLookup.Provider lookup() { return registries; }

    public static final class TypedInputList<T> implements Iterable<T> {
        private final List<T> values;
        TypedInputList(List<T> values) { this.values = values; }
        public boolean isEmpty() { return values.isEmpty(); }
        public Stream<T> stream() { return values.stream(); }
        @Override public Iterator<T> iterator() { return values.iterator(); }
    }

    public static final class ValueInputList implements Iterable<ValueInput> {
        private final List<ValueInput> values;
        ValueInputList(List<ValueInput> values) { this.values = values; }
        public boolean isEmpty() { return values.isEmpty(); }
        public Stream<ValueInput> stream() { return values.stream(); }
        @Override public Iterator<ValueInput> iterator() { return values.iterator(); }
    }
}
