package dev.siliconics;

import dev.siliconics.platform.Platform;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.ReportedException;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.ByteBufCodecs;
import dev.siliconics.mc.StreamCodec;
import dev.siliconics.mc.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** Two packet types, one each way, that carry named messages. Features add a handler for each name they use. */
public final class Packets {
    public record ToClient(String channel, byte[] data) implements CustomPacketPayload {
        public static final Type<ToClient> TYPE = new Type<>(Siliconics.id("to_client"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ToClient> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), ToClient::channel, ByteBufCodecs.BYTE_ARRAY, ToClient::data, ToClient::new);
        @Override public Type<ToClient> type() { return TYPE; }
    }

    public record ToServer(String channel, byte[] data) implements CustomPacketPayload {
        /** Larger messages from a player are refused before they are read. */
        public static final int LIMIT = 30_000;
        public static final Type<ToServer> TYPE = new Type<>(Siliconics.id("to_server"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ToServer> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(64), ToServer::channel, ByteBufCodecs.byteArray(LIMIT), ToServer::data, ToServer::new);
        @Override public Type<ToServer> type() { return TYPE; }
    }

    private static final Map<String, Consumer<RegistryFriendlyByteBuf>> CLIENT = new HashMap<>();
    private static final Map<String, BiConsumer<ServerPlayer, RegistryFriendlyByteBuf>> SERVER = new HashMap<>();

    private Packets() {}

    public static void onClient(String channel, Consumer<RegistryFriendlyByteBuf> handler) { CLIENT.put(channel, handler); }
    public static void onServer(String channel, BiConsumer<ServerPlayer, RegistryFriendlyByteBuf> handler) { SERVER.put(channel, handler); }

    public static byte[] pack(RegistryAccess registries, Consumer<RegistryFriendlyByteBuf> write) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
        try {
            write.accept(buf);
            byte[] out = new byte[buf.readableBytes()];
            buf.readBytes(out);
            return out;
        } finally {
            buf.release();
        }
    }

    public static RegistryFriendlyByteBuf unpack(RegistryAccess registries, byte[] data) { return new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(data), registries); }

    public static void send(ServerPlayer to, String channel, Consumer<RegistryFriendlyByteBuf> write) { Platform.GET.toClient(to, new ToClient(channel, pack(to.level().registryAccess(), write))); }
    public static void sendToServer(RegistryAccess registries, String channel, Consumer<RegistryFriendlyByteBuf> write) { Platform.GET.toServer(new ToServer(channel, pack(registries, write))); }

    /** Runs on the client thread. */
    public static void receive(ToClient message, RegistryAccess registries) {
        var handler = CLIENT.get(message.channel());
        if (handler == null) Siliconics.LOG.warn("No handler for message {}", message.channel());
        else handler.accept(unpack(registries, message.data()));
    }

    /** The game throws a plain RuntimeException for a number that is too long, and this version wraps a tag that cannot be read as if it were writing it. */
    private static boolean unreadable(RuntimeException e) {
        return e instanceof IndexOutOfBoundsException || e instanceof IllegalArgumentException || e instanceof DecoderException || e instanceof ReportedException
                || e instanceof EncoderException && e.getCause() instanceof IOException
                || e.getClass() == RuntimeException.class;
    }

    /** Runs on the server thread. A player can send anything, so a message that cannot be read is dropped rather than crashing the server. */
    public static void receive(ToServer message, ServerPlayer from) {
        var handler = SERVER.get(message.channel());
        if (handler == null) return;
        try {
            handler.accept(from, unpack(from.level().registryAccess(), message.data()));
        } catch (RuntimeException e) {
            if (!unreadable(e)) throw e;
            Siliconics.LOG.warn("Ignored a malformed {} message from {}: {}", message.channel(), from.getScoreboardName(), e.toString());
        }
    }
}
