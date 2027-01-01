package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.CompoundTag;

/** Any tag, as a value that does not change. */
public final class CustomData {
    public static final Codec<CustomData> CODEC = CompoundTag.CODEC.xmap(CustomData::new, d -> d.tag);
    public static final StreamCodec<RegistryFriendlyByteBuf, CustomData> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);
    private final CompoundTag tag;

    private CustomData(CompoundTag tag) { this.tag = tag; }
    public static CustomData of(CompoundTag tag) { return new CustomData(tag.copy()); }
    public CompoundTag copyTag() { return tag.copy(); }
    public boolean isEmpty() { return tag.isEmpty(); }
    @Override public boolean equals(Object o) { return o instanceof CustomData d && tag.equals(d.tag); }
    @Override public int hashCode() { return tag.hashCode(); }
}
