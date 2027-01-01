package dev.siliconics.mc;

import com.google.common.collect.MapMaker;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;

/**
 * One kind of data on a stack. It is kept in the stack's tag, under {@code siliconics}, and read back through its codec. What was read
 * is remembered for as long as that piece of the tag exists, so a value must never be changed after it was set.
 */
public class DataComponentType<T> {
    static final String BOX = "siliconics";
    private static final Map<Tag, Object> READ = new MapMaker().weakKeys().makeMap();

    private final Codec<T> codec;
    private final String name;

    DataComponentType(ResourceLocation id, Codec<T> codec) {
        this.name = id.getPath();
        this.codec = codec;
    }

    public static <T> DataComponentType<T> of(ResourceLocation id, Codec<T> codec) { return new DataComponentType<>(id, codec); }

    public @Nullable T read(@Nullable CompoundTag tag) {
        Tag at = tag == null || !tag.contains(BOX, Tag.TAG_COMPOUND) ? null : tag.getCompound(BOX).get(name);
        if (at == null) return null;
        @SuppressWarnings("unchecked") T known = (T) READ.get(at);
        if (known != null) return known;
        T value = codec.parse(NbtOps.INSTANCE, at).resultOrPartial(e -> LogUtils.getLogger().warn("Unreadable {} on an item: {}", name, e)).orElse(null);
        // Numbers and words are shared by the game between tags, so they cannot say which stack they were read from.
        if (value != null && at instanceof net.minecraft.nbt.CollectionTag<?> || value != null && at instanceof CompoundTag) READ.put(at, value);
        return value;
    }

    /** Writes the value, or takes it away when null. Returns the tag, or null when nothing is left in it. */
    public @Nullable CompoundTag write(@Nullable CompoundTag tag, @Nullable T value) {
        CompoundTag out = tag == null ? new CompoundTag() : tag;
        CompoundTag box = out.getCompound(BOX);
        if (value == null) box.remove(name);
        else {
            Tag at = codec.encodeStart(NbtOps.INSTANCE, value).getOrThrow(false, e -> LogUtils.getLogger().error("Cannot write {}: {}", name, e));
            box.put(name, at);
        }
        if (box.isEmpty()) out.remove(BOX);
        else out.put(BOX, box);
        return out.isEmpty() ? null : out;
    }
}
