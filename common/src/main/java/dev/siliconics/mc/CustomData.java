package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import net.minecraft.nbt.NBTTagCompound;

/** Any tag, as a value that does not change. */
public final class CustomData {
    public static final Codec<CustomData> CODEC = GameCodecs.TAG.xmap(CustomData::new, d -> d.tag);
    public static final StreamCodec<RegistryFriendlyByteBuf, CustomData> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);
    private final NBTTagCompound tag;
    private CustomData(NBTTagCompound tag) { this.tag = tag; }
    public static CustomData of(NBTTagCompound tag) { return new CustomData(tag.copy()); }
    public NBTTagCompound copyTag() { return tag.copy(); }
    @Override public boolean equals(Object o) { return o instanceof CustomData d && tag.equals(d.tag); }
    @Override public int hashCode() { return tag.hashCode(); }
}
