package dev.siliconics.mc;

import net.minecraft.resources.RegistryOps;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import org.slf4j.Logger;

/** Reads saved values out of a compound tag, with the registries at hand for codecs that need them. Never throws on bad data. */
public final class ValueInput {
    private static final Logger LOG = LogUtils.getLogger();
    private final CompoundTag tag;
    private final HolderLookup.Provider registries;
    private final DynamicOps<Tag> ops;

    ValueInput(CompoundTag tag, HolderLookup.Provider registries) {
        this.tag = tag;
        this.registries = registries;
        this.ops = RegistryOps.create(NbtOps.INSTANCE, registries);
    }

    public static ValueInput of(CompoundTag tag, HolderLookup.Provider registries) { return new ValueInput(tag, registries); }

    /** The tag underneath, for game methods on 1.21.1 that still take one. */
    public CompoundTag tag() { return tag; }
    public HolderLookup.Provider registries() { return registries; }

    public <T> Optional<T> read(String name, Codec<T> codec) {
        Tag value = tag.get(name);
        if (value == null) return Optional.empty();
        return codec.parse(ops, value).resultOrPartial(error -> LOG.warn("Skipped saved value {}: {}", name, error));
    }

    public Optional<ValueInput> child(String name) {
        return tag.contains(name, Tag.TAG_COMPOUND) ? Optional.of(new ValueInput(tag.getCompound(name), registries)) : Optional.empty();
    }
    public ValueInput childOrEmpty(String name) { return child(name).orElseGet(() -> new ValueInput(new CompoundTag(), registries)); }

    public Optional<ValueInputList> childrenList(String name) {
        if (!tag.contains(name, Tag.TAG_LIST)) return Optional.empty();
        ListTag list = tag.getList(name, Tag.TAG_COMPOUND);
        List<ValueInput> out = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) out.add(new ValueInput(list.getCompound(i), registries));
        return Optional.of(new ValueInputList(out));
    }
    public ValueInputList childrenListOrEmpty(String name) { return childrenList(name).orElseGet(() -> new ValueInputList(List.of())); }

    public <T> Optional<TypedInputList<T>> list(String name, Codec<T> codec) {
        if (!(tag.get(name) instanceof ListTag list)) return Optional.empty();
        List<T> out = new ArrayList<>(list.size());
        for (Tag t : list) codec.parse(ops, t).resultOrPartial(error -> LOG.warn("Skipped saved value in {}: {}", name, error)).ifPresent(out::add);
        return Optional.of(new TypedInputList<>(out));
    }
    public <T> TypedInputList<T> listOrEmpty(String name, Codec<T> codec) { return list(name, codec).orElseGet(() -> new TypedInputList<>(List.of())); }

    private Optional<NumericTag> number(String name) { return tag.get(name) instanceof NumericTag n ? Optional.of(n) : Optional.empty(); }

    public boolean getBooleanOr(String name, boolean or) { return number(name).map(n -> n.getAsByte() != 0).orElse(or); }
    public byte getByteOr(String name, byte or) { return number(name).map(NumericTag::getAsByte).orElse(or); }
    public int getShortOr(String name, short or) { return number(name).map(NumericTag::getAsShort).orElse(or); }
    public Optional<Integer> getInt(String name) { return number(name).map(NumericTag::getAsInt); }
    public int getIntOr(String name, int or) { return getInt(name).orElse(or); }
    public Optional<Long> getLong(String name) { return number(name).map(NumericTag::getAsLong); }
    public long getLongOr(String name, long or) { return getLong(name).orElse(or); }
    public float getFloatOr(String name, float or) { return number(name).map(NumericTag::getAsFloat).orElse(or); }
    public double getDoubleOr(String name, double or) { return number(name).map(NumericTag::getAsDouble).orElse(or); }
    public Optional<String> getString(String name) { return tag.contains(name, Tag.TAG_STRING) ? Optional.of(tag.getString(name)) : Optional.empty(); }
    public String getStringOr(String name, String or) { return getString(name).orElse(or); }
    public Optional<int[]> getIntArray(String name) { return tag.contains(name, Tag.TAG_INT_ARRAY) ? Optional.of(tag.getIntArray(name)) : Optional.empty(); }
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
