package dev.siliconics.forge;

import dev.siliconics.Packets;
import dev.siliconics.Siliconics;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ComponentSerialization;
import dev.siliconics.mc.CustomPacketPayload;
import dev.siliconics.mc.Menus;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.MenuType;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.Container;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerContainerEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/** The mod's channel. What arrives is read on the network's thread and handled on the game's. */
public final class ForgeNetwork {
    private ForgeNetwork() {}
    private static final SimpleNetworkWrapper CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel(Siliconics.ID);

    private static RegistryFriendlyByteBuf wrap(ByteBuf data) { return new RegistryFriendlyByteBuf(data, RegistryAccess.GAME); }

    public static final class ToClient implements IMessage {
        private Packets.ToClient what;
        public ToClient() {}
        ToClient(Packets.ToClient what) { this.what = what; }
        @Override public void fromBytes(ByteBuf data) { what = Packets.ToClient.CODEC.decode(wrap(data)); }
        @Override public void toBytes(ByteBuf data) { Packets.ToClient.CODEC.encode(wrap(data), what); }
    }
    public static final class ToServer implements IMessage {
        private Packets.ToServer what;
        public ToServer() {}
        ToServer(Packets.ToServer what) { this.what = what; }
        @Override public void fromBytes(ByteBuf data) { what = Packets.ToServer.CODEC.decode(wrap(data)); }
        @Override public void toBytes(ByteBuf data) { Packets.ToServer.CODEC.encode(wrap(data), what); }
    }
    /** A window of the mod opened, with what its client side needs to know from the start. */
    public static final class Open implements IMessage {
        public ResourceLocation type;
        public int id;
        public Component title;
        public byte[] extra;
        public Open() {}
        @Override public void fromBytes(ByteBuf data) {
            RegistryFriendlyByteBuf buf = wrap(data);
            type = buf.readResourceLocation();
            id = buf.readVarInt();
            title = ComponentSerialization.STREAM_CODEC.decode(buf);
            extra = buf.readByteArray();
        }
        @Override public void toBytes(ByteBuf data) {
            RegistryFriendlyByteBuf buf = wrap(data);
            buf.writeResourceLocation(type);
            buf.writeVarInt(id);
            ComponentSerialization.STREAM_CODEC.encode(buf, title);
            buf.writeByteArray(extra);
        }
    }
    /** The server's settings, which decide much of what a client shows. */
    public static final class Settings implements IMessage {
        Map<String, String> values = new HashMap<>();
        public Settings() {}
        Settings(Map<String, String> values) { this.values = values; }
        @Override public void fromBytes(ByteBuf data) {
            RegistryFriendlyByteBuf buf = wrap(data);
            for (int left = buf.readVarInt(); left > 0; left--) values.put(buf.readUtf(), buf.readUtf());
        }
        @Override public void toBytes(ByteBuf data) {
            RegistryFriendlyByteBuf buf = wrap(data);
            buf.writeVarInt(values.size());
            values.forEach((k, v) -> { buf.writeUtf(k); buf.writeUtf(v); });
        }
    }

    static void register() {
        CHANNEL.<ToClient, IMessage>registerMessage((m, c) -> { SiliconicsForge.sides.onClient(() -> Packets.receive(m.what, RegistryAccess.GAME)); return null; }, ToClient.class, 0, Side.CLIENT);
        CHANNEL.<ToServer, IMessage>registerMessage((m, c) -> {
            EntityPlayerMP from = c.getServerHandler().player;
            from.getServerWorld().addScheduledTask(() -> Packets.receive(m.what, from));
            return null;
        }, ToServer.class, 1, Side.SERVER);
        CHANNEL.<Open, IMessage>registerMessage((m, c) -> { SiliconicsForge.sides.onClient(() -> SiliconicsForge.sides.open(m)); return null; }, Open.class, 2, Side.CLIENT);
        CHANNEL.<Settings, IMessage>registerMessage((m, c) -> { SiliconicsForge.sides.onClient(() -> SiliconicsForge.config.follow(m.values)); return null; }, Settings.class, 3, Side.CLIENT);
    }

    /** A player another mod fakes has nobody at the other end. */
    private static boolean real(EntityPlayerMP player) { return !(player instanceof FakePlayer) && player.connection != null && player.connection.netManager.channel() != null; }

    static void toClient(EntityPlayerMP player, CustomPacketPayload payload) { if (real(player)) CHANNEL.sendTo(new ToClient((Packets.ToClient) payload), player); }
    static void toServer(CustomPacketPayload payload) { CHANNEL.sendToServer(new ToServer((Packets.ToServer) payload)); }
    static void settings(EntityPlayerMP player, Map<String, String> values) { if (real(player)) CHANNEL.sendTo(new Settings(values), player); }

    /** As the game opens a chest: the client is told first, then the player starts to listen to what is in the window. */
    static void open(EntityPlayerMP player, MenuProvider menu, Consumer<RegistryFriendlyByteBuf> extra) {
        if (player.openContainer != player.inventoryContainer) player.closeScreen();
        player.getNextWindowId();
        Container made = menu.createMenu(player.currentWindowId, player.inventory, player);
        if (made == null) return;
        MenuType<?> type = Menus.getType(made);
        if (type == null) throw new IllegalStateException(made.getClass() + " has no kind, so no client can show it");
        if (real(player)) {
            Open message = new Open();
            message.type = BuiltInRegistries.MENU.getKey(type);
            message.id = player.currentWindowId;
            message.title = menu.title();
            message.extra = Packets.pack(RegistryAccess.GAME, extra);
            CHANNEL.sendTo(message, player);
        }
        player.openContainer = made;
        made.windowId = player.currentWindowId;
        made.addListener(player);
        MinecraftForge.EVENT_BUS.post(new PlayerContainerEvent.Open(player, made));
    }
}
