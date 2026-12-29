package dev.siliconics.test;

import com.mojang.authlib.GameProfile;
import dev.siliconics.mc.Component;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketChat;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.common.network.handshake.NetworkDispatcher;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.jspecify.annotations.Nullable;

/** Players without a game of their own behind them. What the server sends them stays in a channel that tests can read. */
final class Joining {
    private Joining() {}

    static EntityPlayerMP player(WorldServer level, String name) { return new EntityPlayerMP(level.getMinecraftServer(), level, new GameProfile(UUID.randomUUID(), name), new PlayerInteractionManager(level)); }

    static EmbeddedChannel join(EntityPlayerMP player) {
        var players = player.getServerWorld().getMinecraftServer().getPlayerList();
        NetworkManager connection = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        EmbeddedChannel wire = new EmbeddedChannel(connection);
        // Forge sends the messages of mods through this.
        NetworkDispatcher.allocAndSet(connection, players);
        players.initializeConnectionToPlayer(connection, player, new NetHandlerPlayServer(player.getServerWorld().getMinecraftServer(), connection, player));
        return wire;
    }

    /** The language key of a text, or null when it is plain words. */
    static @Nullable String key(Component text) { return text.vanilla() instanceof TextComponentTranslation t ? t.getKey() : null; }
    /** The keys of the chat messages the server has sent. */
    static List<String> told(EmbeddedChannel wire) {
        List<String> keys = new ArrayList<>();
        wire.flushOutbound();
        for (Object o : wire.outboundMessages()) if (o instanceof SPacketChat chat
                && ReflectionHelper.<ITextComponent, SPacketChat>getPrivateValue(SPacketChat.class, chat, "chatComponent", "field_148919_a") instanceof TextComponentTranslation t) keys.add(t.getKey());
        return keys;
    }
}
