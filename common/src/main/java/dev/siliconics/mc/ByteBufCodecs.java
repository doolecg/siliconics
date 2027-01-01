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
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;

/** The common stream codecs, under the names of newer versions. */
public final class ByteBufCodecs {
    private ByteBufCodecs() {}

    public static final StreamCodec<ByteBuf, Boolean> BOOL = StreamCodec.of(ByteBuf::writeBoolean, ByteBuf::readBoolean);
    public static final StreamCodec<ByteBuf, Double> DOUBLE = StreamCodec.of(ByteBuf::writeDouble, ByteBuf::readDouble);
    public static final StreamCodec<ByteBuf, Integer> VAR_INT = StreamCodec.of((buf, v) -> packet(buf).writeVarInt(v), buf -> packet(buf).readVarInt());
    public static final StreamCodec<ByteBuf, Long> VAR_LONG = StreamCodec.of((buf, v) -> packet(buf).writeVarLong(v), buf -> packet(buf).readVarLong());
    public static final StreamCodec<ByteBuf, String> STRING_UTF8 = stringUtf8(32767);
    public static final StreamCodec<ByteBuf, byte[]> BYTE_ARRAY = byteArray(Integer.MAX_VALUE);

    private static FriendlyByteBuf packet(ByteBuf buf) { return buf instanceof FriendlyByteBuf p ? p : new FriendlyByteBuf(buf); }

    public static StreamCodec<ByteBuf, String> stringUtf8(int longest) {
        return StreamCodec.of((buf, v) -> packet(buf).writeUtf(v, longest), buf -> packet(buf).readUtf(longest));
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
            CompoundTag box = new CompoundTag();
            box.put("v", codec.encodeStart(NbtOps.INSTANCE, v).getOrThrow(false, e -> {}));
            buf.writeNbt(box);
        }, buf -> {
            try {
                // As much as fits in a packet, so that a value a player sends cannot fill the memory.
                CompoundTag box = NbtIo.read(new ByteBufInputStream(buf), new NbtAccounter(2_097_152L));
                return codec.parse(NbtOps.INSTANCE, box.get("v")).getOrThrow(false, e -> {});
            } catch (IOException | RuntimeException e) {
                throw new DecoderException(e);
            }
        });
    }
    public static <T> StreamCodec<RegistryFriendlyByteBuf, Holder<T>> holderRegistry(ResourceKey<? extends Registry<T>> registry) {
        return StreamCodec.of((buf, v) -> buf.writeResourceLocation(v.unwrapKey().orElseThrow().location()),
                buf -> buf.registryAccess().registryOrThrow(registry).getHolderOrThrow(ResourceKey.create(registry, buf.readResourceLocation())));
    }
    public static <B extends ByteBuf, V> StreamCodec.CodecOperation<B, V, List<V>> list() {
        return codec -> StreamCodec.of((buf, v) -> {
            VAR_INT.encode(buf, v.size());
            for (V one : v) codec.encode(buf, one);
        }, buf -> {
            int size = VAR_INT.decode(buf);
            if (size < 0 || size > buf.readableBytes()) throw new DecoderException("List of " + size);
            List<V> out = new ArrayList<>(size);
            for (int i = 0; i < size; i++) out.add(codec.decode(buf));
            return out;
        });
    }
    public static <B extends ByteBuf, V> StreamCodec<B, Optional<V>> optional(StreamCodec<? super B, V> codec) {
        return StreamCodec.of((buf, v) -> {
            buf.writeBoolean(v.isPresent());
            v.ifPresent(one -> codec.encode(buf, one));
        }, buf -> buf.readBoolean() ? Optional.of(codec.decode(buf)) : Optional.empty());
    }
}
