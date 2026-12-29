package dev.siliconics.mc;

import com.google.common.collect.MapMaker;
import com.mojang.serialization.Codec;
import java.util.Map;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.util.Constants;
import org.jspecify.annotations.Nullable;

/**
 * One kind of data on a stack. It is kept in the stack's tag, under {@code siliconics}, and read back through its codec. What was read
 * is remembered for as long as that piece of the tag exists, so a value must never be changed after it was set.
 */
public class DataComponentType<T> {
    static final String BOX = "siliconics";
    private static final Map<NBTBase, Object> READ = new MapMaker().weakKeys().makeMap();
    private final Codec<T> codec;
    private @Nullable String name;

    DataComponentType(Codec<T> codec) { this.codec = codec; }

    public static <T> Builder<T> builder() { return new Builder<>(); }
    public static final class Builder<T> {
        private Codec<T> codec;
        public Builder<T> persistent(Codec<T> codec) { this.codec = codec; return this; }
        /** The tag of a stack is sent whole, so nothing is needed here. */
        public Builder<T> networkSynchronized(StreamCodec<? super RegistryFriendlyByteBuf, T> stream) { return this; }
        public DataComponentType<T> build() { return new DataComponentType<>(codec); }
    }
    public void named(ResourceLocation id) { name = id.getPath(); }
    private String name() { if (name == null) throw new IllegalStateException("A kind of data is used before it is registered"); return name; }

    public @Nullable T read(@Nullable NBTTagCompound tag) {
        NBTBase at = tag == null || !tag.hasKey(BOX, Constants.NBT.TAG_COMPOUND) ? null : tag.getCompoundTag(BOX).getTag(name());
        if (at == null) return null;
        @SuppressWarnings("unchecked") T known = (T) READ.get(at);
        if (known != null) return known;
        T value = codec.parse(NbtOps.INSTANCE, at).resultOrPartial(e -> LogUtils.getLogger().warn("Unreadable {} on an item: {}", name, e)).orElse(null);
        if (value != null) READ.put(at, value);
        return value;
    }
    /** Writes the value, or takes it away when null. Returns the tag, or null when nothing is left in it. */
    public @Nullable NBTTagCompound write(@Nullable NBTTagCompound tag, @Nullable T value) {
        NBTTagCompound out = tag == null ? new NBTTagCompound() : tag;
        NBTTagCompound box = out.getCompoundTag(BOX);
        if (value == null) box.removeTag(name());
        else {
            NBTBase at = codec.encodeStart(NbtOps.INSTANCE, value).getOrThrow(e -> new IllegalStateException("Cannot write " + name + ": " + e));
            box.setTag(name(), at);
            READ.put(at, value);
        }
        if (box.isEmpty()) out.removeTag(BOX);
        else out.setTag(BOX, box);
        return out.isEmpty() ? null : out;
    }
}
