package dev.siliconics.gear;

import dev.siliconics.Packets;
import dev.siliconics.Text;
import dev.siliconics.core.security.Right;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Remote;
import dev.siliconics.platform.Platform;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** The network map of one device's network. The whole graph is sent once, and after that only what changed. */
public final class MapMenu extends SyncedMenu {
    public static final int OPEN = 0;
    public static final String CHANNEL = "gear.map";
    private static final int EVERY = 10;

    public final long anchor;
    private final @Nullable NetDevice device;
    private MapView sent = MapView.EMPTY;
    private int age;

    /** Client side: the map as last received. */
    public final Map<Long, MapView.Node> devices = new TreeMap<>();
    public final Map<MapView.Key, MapView.Link> links = new LinkedHashMap<>();
    /** Grows with every change, so that the screen knows when to lay the map out again. */
    public int revision;

    // Nothing is sent with the opening: the map itself arrives as the first change.
    public MapMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) { this(id, inventory, 0, null); }

    /** Server side: the map of the network this device is in. {@link #open} checks the right to look first. */
    public MapMenu(int id, Inventory inventory, NetDevice device) { this(id, inventory, device.id(), device); }

    private MapMenu(int id, Inventory inventory, long anchor, @Nullable NetDevice device) {
        super(Gear.MAP_MENU.get(), id, inventory);
        this.anchor = anchor;
        this.device = device;
    }

    /** Opens the map of the network a device is in, if the player may look at it. */
    public static boolean open(ServerPlayer player, NetDevice d) {
        if (d.id() == 0 || !d.networks().allows(player, d.id(), Right.VIEW)) {
            player.displayClientMessage(Component.translatable("siliconics.refused.view"), true);
            return false;
        }
        Platform.GET.openMenu(player, new SimpleMenuProvider((id, inventory, who) -> new MapMenu(id, inventory, d), Text.of("map.title")), buf -> {});
        return true;
    }

    @Override public boolean stillValid(Player who) {
        if (device == null) return true;
        return device.id() == anchor && device.networks().device(anchor) == device
                && who instanceof ServerPlayer p && device.networks().allows(p, anchor, Right.VIEW);
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (device == null || !(player instanceof ServerPlayer to) || age++ % EVERY != 0 || !stillValid(to)) return;
        MapView now = MapView.of(device.networks(), anchor);
        MapView.Changes changes = now.changesFrom(sent);
        if (changes.isEmpty()) return;
        sent = now;
        Packets.send(to, CHANNEL, buf -> { buf.writeVarInt(containerId); MapView.write(buf, changes); });
    }

    /** Client side: takes in what the server sent after the menu number. */
    public void apply(RegistryFriendlyByteBuf buf) {
        MapView.Changes changes = MapView.read(buf);
        for (long id : changes.gone()) devices.remove(id);
        for (MapView.Key key : changes.goneLinks()) links.remove(key);
        for (MapView.Node n : changes.nodes()) devices.put(n.id(), n);
        for (MapView.Link l : changes.links()) links.put(l.key(), l);
        revision++;
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {}
    @Override public void read(RegistryFriendlyByteBuf buf) {}

    @Override protected void action(ServerPlayer from, int action, RegistryFriendlyByteBuf buf) {
        if (action != OPEN) return;
        long id = buf.readVarLong();
        if (device == null || !device.networks().graph().networkOf(anchor).contains(id)) return;
        NetDevice target = device.networks().device(id);
        if (target != null) Remote.open(from, target);
    }
}
