package dev.siliconics.forge;

import dev.siliconics.Packets;
import dev.siliconics.Siliconics;
import dev.siliconics.forge.client.ClientMessages;
import dev.siliconics.mc.CustomPacketPayload;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.StreamCodec;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** The two packet types of the mod on a channel of their own. */
final class ForgeNetwork {
    private ForgeNetwork() {}
    private static final String VERSION = "1";
    private static final RegistryAccess BUILT_IN = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(Siliconics.id("main"), () -> VERSION, VERSION::equals, VERSION::equals);

    static void register() {
        CHANNEL.registerMessage(0, Packets.ToClient.class, (m, buf) -> write(Packets.ToClient.CODEC, m, buf), buf -> read(Packets.ToClient.CODEC, buf), ForgeNetwork::toClient,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(1, Packets.ToServer.class, (m, buf) -> write(Packets.ToServer.CODEC, m, buf), buf -> read(Packets.ToServer.CODEC, buf), ForgeNetwork::toServer,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    private static <T> void write(StreamCodec<RegistryFriendlyByteBuf, T> codec, T message, FriendlyByteBuf buf) { codec.encode(new RegistryFriendlyByteBuf(buf, BUILT_IN), message); }
    private static <T> T read(StreamCodec<RegistryFriendlyByteBuf, T> codec, FriendlyByteBuf buf) { return codec.decode(new RegistryFriendlyByteBuf(buf, BUILT_IN)); }

    private static void toClient(Packets.ToClient message, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientMessages.receive(message)));
        context.get().setPacketHandled(true);
    }
    private static void toServer(Packets.ToServer message, Supplier<NetworkEvent.Context> context) {
        ServerPlayer from = context.get().getSender();
        if (from != null) context.get().enqueueWork(() -> Packets.receive(message, from));
        context.get().setPacketHandled(true);
    }

    static void send(ServerPlayer player, CustomPacketPayload payload) {
        // A player without the mod's channel, such as one another mod fakes, cannot be sent to.
        if (CHANNEL.isRemotePresent(player.connection.connection)) CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), payload);
    }
    static void send(CustomPacketPayload payload) { CHANNEL.sendToServer(payload); }
}
