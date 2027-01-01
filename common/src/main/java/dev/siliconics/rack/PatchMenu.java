package dev.siliconics.rack;

import dev.siliconics.Packets;
import dev.siliconics.core.net.PortRef;
import dev.siliconics.core.net.Run;
import dev.siliconics.core.security.Right;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Remote;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The ports of a patch panel: which unit each leads to, and whether its cable has got there. */
public final class PatchMenu extends SyncedMenu {
    public static final int LINK = 0;
    public static final int EMPTY = 0, WAITING = 1, THROUGH = 2;

    /** @param unit the rack unit the port leads to, or -1 */
    public record Port(int state, int unit) {}
    /** A unit a port can lead to. */
    public record Choice(int at, UnitType type, String name) {}

    public List<Port> ports = new ArrayList<>();
    public List<Choice> choices = List.of();
    private final @Nullable RackEntity rack;
    private final @Nullable PatchPanel panel;

    public PatchMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) { this(id, inventory, null, null); }
    public PatchMenu(int id, Inventory inventory, @Nullable RackEntity rack, @Nullable PatchPanel panel) {
        super(Rack.PATCH_MENU.get(), id, inventory);
        this.rack = rack;
        this.panel = panel;
        for (int i = 0; i < PatchPanel.PORTS; i++) ports.add(new Port(EMPTY, -1));
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
    @Override public boolean stillValid(Player player) { return panel == null || Remote.stillValid(player, panel); }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        for (int i = 0; i < PatchPanel.PORTS; i++) {
            buf.writeVarInt(panel.runAt(i) == 0 ? EMPTY : panel.through(i) ? THROUGH : WAITING);
            buf.writeVarInt(panel.link(i) + 1);
        }
        List<RackEntity.Fitted> units = rack.fitted().stream().filter(f -> rack.linkable(f.at()) != null).toList();
        buf.writeVarInt(units.size());
        for (RackEntity.Fitted f : units) {
            buf.writeVarInt(f.at());
            buf.writeEnum(f.type());
            buf.writeUtf(f.device().customName());
        }
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        List<Port> out = new ArrayList<>();
        for (int i = 0; i < PatchPanel.PORTS; i++) out.add(new Port(buf.readVarInt(), buf.readVarInt() - 1));
        ports = out;
        List<Choice> units = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) units.add(new Choice(buf.readVarInt(), buf.readEnum(UnitType.class), buf.readUtf()));
        choices = units;
    }

    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        if (action == LINK) link(player, buf.readVarInt(), buf.readVarInt() - 1);
    }

    /** Server side: links a port as the screen would. Returns false if it was refused. */
    public boolean perform(ServerPlayer player, int action, Consumer<RegistryFriendlyByteBuf> arguments) {
        RegistryFriendlyByteBuf buf = Packets.unpack(player.level().registryAccess(), Packets.pack(player.level().registryAccess(), arguments));
        return action == LINK && link(player, buf.readVarInt(), buf.readVarInt() - 1);
    }

    /** A link moves a cable from one device to another, so it needs the rights of laying it on each. */
    private boolean link(ServerPlayer player, int port, int unit) {
        if (panel == null || panel.id() == 0 || port < 0 || port >= PatchPanel.PORTS || unit < -1 || unit >= RackEntity.UNITS) return false;
        if (!Remote.near(player, rack) || unit >= 0 && rack.linkable(unit) == null) return false;
        Networks n = panel.networks();
        if (!n.allows(player, panel.id(), Right.MANAGE)) return false;
        List<NetDevice> touched = new ArrayList<>(List.of(panel));
        for (int at : new int[] {unit, panel.link(port)}) if (rack.linkable(at) != null) touched.add(rack.linkable(at));
        for (NetDevice d : touched) if (!n.allows(player, d.id(), Right.REWIRE)) return false;
        Run run = n.graph().run(panel.runAt(port));
        if (run != null) for (PortRef end : List.of(run.a(), run.b())) if (!n.allows(player, end.device(), Right.REWIRE)) return false;
        if (run != null && unit >= 0 && (!n.mayJoin(player, run.a().device(), rack.linkable(unit).id()) || !n.mayJoin(player, run.b().device(), rack.linkable(unit).id()))) return false;
        panel.link(port, unit);
        syncSoon();
        return true;
    }
}
