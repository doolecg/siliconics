package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufInputStream;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTSizeTracker;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;

/** The common stream codecs. */
public final class ByteBufCodecs {
    private ByteBufCodecs() {}

    public static final StreamCodec<ByteBuf, Boolean> BOOL = StreamCodec.of(ByteBuf::writeBoolean, ByteBuf::readBoolean);
    public static final StreamCodec<ByteBuf, Double> DOUBLE = StreamCodec.of(ByteBuf::writeDouble, ByteBuf::readDouble);
    public static final StreamCodec<ByteBuf, Integer> VAR_INT = StreamCodec.of((buf, v) -> packet(buf).writeVarInt(v), buf -> packet(buf).readVarInt());
    public static final StreamCodec<ByteBuf, Long> VAR_LONG = StreamCodec.of((buf, v) -> packet(buf).writeVarLong(v), buf -> packet(buf).readVarLong());
    public static final StreamCodec<ByteBuf, String> STRING_UTF8 = stringUtf8(32767);
    public static final StreamCodec<ByteBuf, byte[]> BYTE_ARRAY = byteArray(Integer.MAX_VALUE);

    private static PacketBuffer packet(ByteBuf buf) { return buf instanceof PacketBuffer p ? p : new PacketBuffer(buf); }

    public static StreamCodec<ByteBuf, String> stringUtf8(int longest) {
        return StreamCodec.of((buf, v) -> {
            if (v.length() > longest) throw new EncoderException("Text of " + v.length() + " letters, " + longest + " allowed");
            packet(buf).writeString(v);
        }, buf -> packet(buf).readString(longest));
    }
    public static StreamCodec<ByteBuf, byte[]> byteArray(int longest) {
        return StreamCodec.of((buf, v) -> {
            if (v.length > longest) throw new EncoderException(v.length + " bytes, " + longest + " allowed");
            packet(buf).writeByteArray(v);
        }, buf -> packet(buf).readByteArray(Math.min(longest, buf.readableBytes())));
    }
    /** Sends a value in its saved form. */
    public static <T> StreamCodec<RegistryFriendlyByteBuf, T> fromCodecWithRegistries(Codec<T> codec) {
        return StreamCodec.of((buf, v) -> {
            NBTTagCompound box = new NBTTagCompound();
            box.setTag("v", codec.encodeStart(buf.registryAccess().createSerializationContext(NbtOps.INSTANCE), v).getOrThrow(EncoderException::new));
            buf.writeCompoundTag(box);
        }, buf -> {
            try {
                // As much as fits in a packet, so that a value a player sends cannot fill the memory.
                NBTTagCompound box = CompressedStreamTools.read(new ByteBufInputStream(buf), new NBTSizeTracker(2_097_152L));
                return codec.parse(buf.registryAccess().createSerializationContext(NbtOps.INSTANCE), box.getTag("v")).getOrThrow(DecoderException::new);
            } catch (IOException | RuntimeException e) {
                throw new DecoderException(e);
            }
        });
    }
    public static <T> StreamCodec<RegistryFriendlyByteBuf, Holder<T>> holderRegistry(ResourceKey<? extends Registry<T>> registry) {
        return StreamCodec.of((buf, v) -> buf.writeUtf(Registries.<T>named(registry).getKey(v.value()).toString()),
                buf -> Registries.<T>named(registry).getHolderOrThrow(ResourceKey.create(registry, new ResourceLocation(buf.readUtf(256)))));
    }
    public static <B extends ByteBuf, V> StreamCodec.CodecOperation<B, V, List<V>> list() {
        return codec -> StreamCodec.of((buf, v) -> { VAR_INT.encode(buf, v.size()); for (V one : v) codec.encode(buf, one); }, buf -> {
            int size = VAR_INT.decode(buf);
            if (size < 0 || size > buf.readableBytes()) throw new DecoderException("List of " + size);
            List<V> out = new ArrayList<>(size);
            for (int i = 0; i < size; i++) out.add(codec.decode(buf));
            return out;
        });
    }
    public static <B extends ByteBuf, V> StreamCodec<B, Optional<V>> optional(StreamCodec<? super B, V> codec) {
        return StreamCodec.of((buf, v) -> { buf.writeBoolean(v.isPresent()); v.ifPresent(one -> codec.encode(buf, one)); }, buf -> buf.readBoolean() ? Optional.of(codec.decode(buf)) : Optional.empty());
    }
}
