package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import java.util.stream.IntStream;

public final class UUIDUtil {
    private UUIDUtil() {}

    public static final Codec<UUID> CODEC = Codec.INT_STREAM.comapFlatMap(s -> {
        int[] i = s.limit(5).toArray();
        return i.length == 4 ? DataResult.success(new UUID((long) i[0] << 32 | i[1] & 0xFFFFFFFFL, (long) i[2] << 32 | i[3] & 0xFFFFFFFFL)) : DataResult.error(() -> "A UUID has four numbers");
    }, id -> IntStream.of((int) (id.getMostSignificantBits() >> 32), (int) id.getMostSignificantBits(), (int) (id.getLeastSignificantBits() >> 32), (int) id.getLeastSignificantBits()));
    public static final Codec<UUID> STRING_CODEC = Codec.STRING.comapFlatMap(s -> {
        try {
            return DataResult.success(UUID.fromString(s));
        } catch (IllegalArgumentException e) {
            return DataResult.error(() -> "Not a UUID: " + s);
        }
    }, UUID::toString);
    public static final StreamCodec<ByteBuf, UUID> STREAM_CODEC = StreamCodec.of((buf, id) -> { buf.writeLong(id.getMostSignificantBits()); buf.writeLong(id.getLeastSignificantBits()); }, buf -> new UUID(buf.readLong(), buf.readLong()));
}
