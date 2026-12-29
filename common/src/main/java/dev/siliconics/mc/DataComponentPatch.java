package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.nbt.NBTTagCompound;
import org.jspecify.annotations.Nullable;

/** Everything that makes a stack differ from a plain one of its item: the damage value, the tag, and what other mods attached to it. */
public record DataComponentPatch(int meta, @Nullable NBTTagCompound tag, @Nullable NBTTagCompound attached) {
    public static final DataComponentPatch EMPTY = new DataComponentPatch(0, null, null);
    public static final Codec<DataComponentPatch> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.optionalFieldOf("damage", 0).forGetter(DataComponentPatch::meta),
            GameCodecs.TAG.optionalFieldOf("tag").forGetter(p -> Optional.ofNullable(p.tag)), GameCodecs.TAG.optionalFieldOf("attached").forGetter(p -> Optional.ofNullable(p.attached)))
            .apply(i, (meta, tag, attached) -> of(meta, tag.orElse(null), attached.orElse(null))));

    /** Neither tag must be changed any more. */
    static DataComponentPatch of(int meta, @Nullable NBTTagCompound tag, @Nullable NBTTagCompound attached) {
        boolean none = tag == null || tag.isEmpty(), alone = attached == null || attached.isEmpty();
        return meta == 0 && none && alone ? EMPTY : new DataComponentPatch(meta, none ? null : tag, alone ? null : attached);
    }
    /** What is left once the number that makes it this kind is taken off. */
    public DataComponentPatch without(Kind kind) { return kind.data() == 0 ? this : of(meta - kind.data(), tag, attached); }
    public boolean isEmpty() { return meta == 0 && tag == null && attached == null; }
    public <T> Optional<T> get(DataComponentType<T> type) { return Optional.ofNullable(type.read(tag)); }
}
