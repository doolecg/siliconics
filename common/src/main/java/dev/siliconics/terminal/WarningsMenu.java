package dev.siliconics.terminal;

import dev.siliconics.core.security.Right;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.NetDevice;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The screen of the warning monitor. It only shows things. */
public final class WarningsMenu extends SyncedMenu {
    private final @Nullable WarningMonitorEntity monitor;
    private List<Warnings.Row> rows = List.of();
    private boolean joined;

    WarningsMenu(int id, Inventory inventory, @Nullable WarningMonitorEntity monitor) {
        super(Terminals.WARNINGS_MENU.get(), id, inventory);
        this.monitor = monitor;
    }
    /** The client's copy. */
    WarningsMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) { this(id, inventory, (WarningMonitorEntity) null); }

    public List<Warnings.Row> rows() { return rows; }
    /** Whether the monitor has power and a network. */
    public boolean joined() { return joined; }

    @Override public void broadcastChanges() {
        rows = monitor.rows();
        joined = monitor.monitor().network() != null;
        super.broadcastChanges();
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) { buf.writeBoolean(joined); Warnings.write(buf, rows); }
    @Override public void read(RegistryFriendlyByteBuf buf) { joined = buf.readBoolean(); rows = Warnings.read(buf); }
    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {}

    @Override public boolean stillValid(Player player) {
        if (monitor == null) return true;
        NetDevice d = monitor.monitor();
        return !monitor.isRemoved() && Container.stillValidBlockEntity(monitor, player) && player instanceof ServerPlayer p && d.networks().allows(p, d.id(), Right.VIEW);
    }
    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
