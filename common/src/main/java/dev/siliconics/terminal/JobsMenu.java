package dev.siliconics.terminal;

import dev.siliconics.core.security.Right;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The screen of the job monitor: every job of the network, and a button to cancel each. */
public final class JobsMenu extends SyncedMenu {
    public static final int CANCEL_JOB = 0;

    private final @Nullable JobMonitorEntity monitor;
    private List<Jobs.Row> rows = List.of();

    JobsMenu(int id, Inventory inventory, @Nullable JobMonitorEntity monitor) {
        super(Terminals.JOBS_MENU.get(), id, inventory);
        this.monitor = monitor;
    }
    /** The client's copy. */
    JobsMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) { this(id, inventory, (JobMonitorEntity) null); }

    public List<Jobs.Row> jobRows() { return rows; }

    private @Nullable Network network() { return monitor == null ? null : monitor.monitor().network(); }

    private boolean allows(Right right) {
        if (monitor == null || !(player instanceof ServerPlayer p)) return false;
        NetDevice d = monitor.monitor();
        return d.networks().allows(p, d.id(), right);
    }

    @Override public void broadcastChanges() {
        rows = Jobs.rows(network());
        super.broadcastChanges();
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) { Jobs.write(buf, rows); }
    @Override public void read(RegistryFriendlyByteBuf buf) { rows = Jobs.read(buf); }

    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {
        Network n = network();
        if (action == CANCEL_JOB && n != null && allows(Right.CRAFT)) {
            Jobs.cancel(n, buf.readVarInt());
            syncSoon();
        }
    }

    @Override public boolean stillValid(Player player) {
        return monitor == null || !monitor.isRemoved() && Container.stillValidBlockEntity(monitor, player) && allows(Right.VIEW);
    }
    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
