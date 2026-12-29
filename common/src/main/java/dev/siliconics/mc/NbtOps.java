package dev.siliconics.mc;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagByte;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagDouble;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagInt;
import net.minecraft.nbt.NBTTagIntArray;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagLongArray;
import net.minecraft.nbt.NBTTagShort;
import net.minecraft.nbt.NBTTagString;
import org.jspecify.annotations.Nullable;

/** NBT as a form that codecs read and write. */
public final class NbtOps implements DynamicOps<NBTBase> {
    public static final NbtOps INSTANCE = new NbtOps();
    /** Nothing at all. The game's own end tag cannot be made from outside, so an empty text that is only ever compared stands for it. */
    private static final NBTBase NOTHING = new NBTTagString("");
    private NbtOps() {}

    @Override public NBTBase empty() { return NOTHING; }
    @Override public NBTBase emptyMap() { return new NBTTagCompound(); }
    @Override public NBTBase emptyList() { return new NBTTagList(); }

    @Override public <U> U convertTo(DynamicOps<U> to, NBTBase t) {
        if (t == NOTHING) return to.empty();
        return switch (t) {
            case NBTTagByte n -> to.createByte(n.getByte());
            case NBTTagShort n -> to.createShort(n.getShort());
            case NBTTagInt n -> to.createInt(n.getInt());
            case NBTTagLong n -> to.createLong(n.getLong());
            case NBTTagFloat n -> to.createFloat(n.getFloat());
            case NBTTagDouble n -> to.createDouble(n.getDouble());
            case NBTTagString s -> to.createString(s.getString());
            case NBTTagByteArray a -> to.createByteList(ByteBuffer.wrap(a.getByteArray()));
            case NBTTagIntArray a -> to.createIntList(IntStream.of(a.getIntArray()));
            case NBTTagLongArray a -> to.createLongList(LongStream.of(longs(a)));
            case NBTTagList l -> convertList(to, l);
            case NBTTagCompound c -> convertMap(to, c);
            default -> to.empty();
        };
    }

    @Override public DataResult<Number> getNumberValue(NBTBase t) {
        return switch (t) {
            case NBTTagByte n -> DataResult.success(n.getByte());
            case NBTTagShort n -> DataResult.success(n.getShort());
            case NBTTagInt n -> DataResult.success(n.getInt());
            case NBTTagLong n -> DataResult.success(n.getLong());
            case NBTTagFloat n -> DataResult.success(n.getFloat());
            case NBTTagDouble n -> DataResult.success(n.getDouble());
            default -> DataResult.error(() -> "Not a number");
        };
    }
    @Override public NBTBase createNumeric(Number n) { return new NBTTagDouble(n.doubleValue()); }
    @Override public NBTBase createByte(byte v) { return new NBTTagByte(v); }
    @Override public NBTBase createShort(short v) { return new NBTTagShort(v); }
    @Override public NBTBase createInt(int v) { return new NBTTagInt(v); }
    @Override public NBTBase createLong(long v) { return new NBTTagLong(v); }
    @Override public NBTBase createFloat(float v) { return new NBTTagFloat(v); }
    @Override public NBTBase createDouble(double v) { return new NBTTagDouble(v); }
    @Override public NBTBase createBoolean(boolean v) { return new NBTTagByte((byte) (v ? 1 : 0)); }
    @Override public DataResult<String> getStringValue(NBTBase t) { return t instanceof NBTTagString s && t != NOTHING ? DataResult.success(s.getString()) : DataResult.error(() -> "Not a text"); }
    @Override public NBTBase createString(String v) { return new NBTTagString(v); }

    /** 1.12.2 lists hold one kind only. Others are wrapped, as the game itself does in newer versions. */
    private static NBTBase list(List<NBTBase> all) {
        boolean mixed = false;
        for (NBTBase t : all) mixed |= t.getId() != all.get(0).getId();
        NBTTagList out = new NBTTagList();
        for (NBTBase t : all) {
            if (mixed) { NBTTagCompound box = new NBTTagCompound(); box.setTag("", t); out.appendTag(box); }
            else out.appendTag(t);
        }
        return out;
    }
    private static NBTBase unwrap(NBTBase t) { return t instanceof NBTTagCompound c && c.getSize() == 1 && c.hasKey("") ? c.getTag("") : t; }
    private static @Nullable List<NBTBase> entries(NBTBase t) {
        List<NBTBase> out = new ArrayList<>();
        switch (t) {
            case NBTTagList l -> { for (NBTBase one : l) out.add(unwrap(one)); }
            case NBTTagByteArray a -> { for (byte b : a.getByteArray()) out.add(new NBTTagByte(b)); }
            case NBTTagIntArray a -> { for (int i : a.getIntArray()) out.add(new NBTTagInt(i)); }
            case NBTTagLongArray a -> { for (long v : longs(a)) out.add(new NBTTagLong(v)); }
            default -> { return null; }
        }
        return out;
    }
    /** The game gives no way to read this one. */
    private static long[] longs(NBTTagLongArray a) {
        String text = a.toString();
        String inner = text.substring(text.indexOf(';') + 1, text.length() - 1);
        return inner.isEmpty() ? new long[0] : Arrays.stream(inner.split(",")).mapToLong(s -> Long.parseLong(s.substring(0, s.length() - 1))).toArray();
    }

    @Override public DataResult<NBTBase> mergeToList(NBTBase list, NBTBase value) { return mergeToList(list, List.of(value)); }
    @Override public DataResult<NBTBase> mergeToList(NBTBase list, List<NBTBase> values) {
        List<NBTBase> out = list == NOTHING ? new ArrayList<>() : entries(list);
        if (out == null) return DataResult.error(() -> "Not a list: " + list, list);
        out.addAll(values);
        return DataResult.success(list(out));
    }
    /** The builder that codecs bring along needs a newer Guava than the game has. */
    @Override public RecordBuilder<NBTBase> mapBuilder() { return new Fields(); }
    private static final class Fields extends RecordBuilder.AbstractStringBuilder<NBTBase, NBTTagCompound> {
        Fields() { super(INSTANCE); }
        @Override protected NBTTagCompound initBuilder() { return new NBTTagCompound(); }
        @Override protected NBTTagCompound append(String key, NBTBase value, NBTTagCompound to) { to.setTag(key, value); return to; }
        @Override protected DataResult<NBTBase> build(NBTTagCompound made, @Nullable NBTBase before) {
            if (before == null || before == NOTHING) return DataResult.success(made);
            if (!(before instanceof NBTTagCompound c)) return DataResult.error(() -> "Not a map: " + before, before);
            NBTTagCompound out = c.copy();
            for (String key : made.getKeySet()) out.setTag(key, made.getTag(key));
            return DataResult.success(out);
        }
    }
    @Override public DataResult<NBTBase> mergeToMap(NBTBase map, NBTBase key, NBTBase value) {
        if (map != NOTHING && !(map instanceof NBTTagCompound)) return DataResult.error(() -> "Not a map: " + map, map);
        if (!(key instanceof NBTTagString name)) return DataResult.error(() -> "Not a text as key: " + key, map);
        NBTTagCompound out = map instanceof NBTTagCompound c ? c.copy() : new NBTTagCompound();
        out.setTag(name.getString(), value);
        return DataResult.success(out);
    }
    @Override public DataResult<Stream<Pair<NBTBase, NBTBase>>> getMapValues(NBTBase t) {
        return t instanceof NBTTagCompound c ? DataResult.success(c.getKeySet().stream().map(k -> Pair.of(createString(k), c.getTag(k)))) : DataResult.error(() -> "Not a map: " + t);
    }
    @Override public DataResult<MapLike<NBTBase>> getMap(NBTBase t) {
        if (!(t instanceof NBTTagCompound c)) return DataResult.error(() -> "Not a map: " + t);
        return DataResult.success(new MapLike<>() {
            @Override public @Nullable NBTBase get(NBTBase key) { return key instanceof NBTTagString s ? get(s.getString()) : null; }
            @Override public @Nullable NBTBase get(String key) { return c.hasKey(key) ? c.getTag(key) : null; }
            @Override public Stream<Pair<NBTBase, NBTBase>> entries() { return c.getKeySet().stream().map(k -> Pair.of(createString(k), c.getTag(k))); }
            @Override public String toString() { return "MapLike[" + c + "]"; }
        });
    }
    @Override public NBTBase createMap(Stream<Pair<NBTBase, NBTBase>> map) {
        NBTTagCompound out = new NBTTagCompound();
        map.forEach(e -> out.setTag(((NBTTagString) e.getFirst()).getString(), e.getSecond()));
        return out;
    }
    @Override public DataResult<Stream<NBTBase>> getStream(NBTBase t) {
        List<NBTBase> all = entries(t);
        return all == null ? DataResult.error(() -> "Not a list") : DataResult.success(all.stream());
    }
    @Override public NBTBase createList(Stream<NBTBase> all) { return list(all.collect(Collectors.toList())); }
    @Override public DataResult<ByteBuffer> getByteBuffer(NBTBase t) { return t instanceof NBTTagByteArray a ? DataResult.success(ByteBuffer.wrap(a.getByteArray())) : DynamicOps.super.getByteBuffer(t); }
    @Override public NBTBase createByteList(ByteBuffer in) {
        ByteBuffer from = in.duplicate();
        from.clear();
        byte[] out = new byte[in.capacity()];
        from.get(out);
        return new NBTTagByteArray(out);
    }
    @Override public DataResult<IntStream> getIntStream(NBTBase t) { return t instanceof NBTTagIntArray a ? DataResult.success(Arrays.stream(a.getIntArray())) : DynamicOps.super.getIntStream(t); }
    @Override public NBTBase createIntList(IntStream in) { return new NBTTagIntArray(in.toArray()); }
    @Override public DataResult<LongStream> getLongStream(NBTBase t) { return t instanceof NBTTagLongArray a ? DataResult.success(Arrays.stream(longs(a))) : DynamicOps.super.getLongStream(t); }
    @Override public NBTBase createLongList(LongStream in) { return new NBTTagLongArray(in.toArray()); }
    @Override public NBTBase remove(NBTBase t, String key) {
        if (!(t instanceof NBTTagCompound c)) return t;
        NBTTagCompound out = c.copy();
        out.removeTag(key);
        return out;
    }
    @Override public String toString() { return "NBT"; }
}
