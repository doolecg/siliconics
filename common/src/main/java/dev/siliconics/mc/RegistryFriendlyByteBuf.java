package dev.siliconics.mc;

import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.EncoderException;
import java.util.UUID;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/** A packet buffer with the names and helpers of newer versions. */
public final class RegistryFriendlyByteBuf extends PacketBuffer {
    private final RegistryAccess registries;

    public RegistryFriendlyByteBuf(ByteBuf data, RegistryAccess registries) { super(data); this.registries = registries; }

    public RegistryAccess registryAccess() { return registries; }

    public <E extends Enum<E>> E readEnum(Class<E> type) { return readEnumValue(type); }
    @Override public RegistryFriendlyByteBuf writeEnumValue(Enum<?> value) { super.writeEnumValue(value); return this; }
    public RegistryFriendlyByteBuf writeEnum(Enum<?> value) { return writeEnumValue(value); }
    public String readUtf() { return readString(32767); }
    public String readUtf(int longest) { return readString(longest); }
    public RegistryFriendlyByteBuf writeUtf(String text) { writeString(text); return this; }
    public RegistryFriendlyByteBuf writeUtf(String text, int longest) {
        if (text.length() > longest) throw new EncoderException("Text of " + text.length() + " letters, " + longest + " allowed");
        return writeUtf(text);
    }
    public UUID readUUID() { return readUniqueId(); }
    public RegistryFriendlyByteBuf writeUUID(UUID id) { writeUniqueId(id); return this; }
    @Override public RegistryFriendlyByteBuf writeVarInt(int value) { super.writeVarInt(value); return this; }
    @Override public RegistryFriendlyByteBuf writeVarLong(long value) { super.writeVarLong(value); return this; }
    @Override public RegistryFriendlyByteBuf writeBlockPos(BlockPos pos) { super.writeBlockPos(pos); return this; }
    @Override public RegistryFriendlyByteBuf writeByteArray(byte[] data) { super.writeByteArray(data); return this; }
    @Override public RegistryFriendlyByteBuf writeLongArray(long[] data) { super.writeLongArray(data); return this; }
    /** The game's own way to read these is not on a server. */
    public long[] readLongArray() {
        int n = readVarInt();
        if (n < 0 || n > readableBytes() / 8) throw new io.netty.handler.codec.DecoderException("too many numbers: " + n);
        long[] out = new long[n];
        for (int i = 0; i < n; i++) out[i] = readLong();
        return out;
    }

    public <T> @Nullable T readNullable(StreamDecoder<? super RegistryFriendlyByteBuf, T> read) { return readBoolean() ? read.decode(this) : null; }
    public <T> void writeNullable(@Nullable T value, StreamEncoder<? super RegistryFriendlyByteBuf, T> write) {
        writeBoolean(value != null);
        if (value != null) write.encode(this, value);
    }
}
