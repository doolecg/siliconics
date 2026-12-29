package dev.siliconics.terminal;

import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.NetDevice;
import java.util.List;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The screen of the warning monitor. It only shows things. */
public final class WarningsMenu extends SyncedMenu {
    private final @Nullable WarningMonitorEntity monitor;
    private List<Warnings.Row> rows = List.of();
    private boolean joined;

    WarningsMenu(int id, InventoryPlayer inventory, @Nullable WarningMonitorEntity monitor) {
        super(Terminals.WARNINGS_MENU.get(), id, inventory);
        this.monitor = monitor;
    }
    /** The client's copy. */
    WarningsMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf buf) { this(id, inventory, (WarningMonitorEntity) null); }

    public List<Warnings.Row> rows() { return rows; }
    /** Whether the monitor has power and a network. */
    public boolean joined() { return joined; }

    @Override public void detectAndSendChanges() {
        rows = monitor.rows();
        joined = monitor.monitor().network() != null;
        super.detectAndSendChanges();
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) { buf.writeBoolean(joined); Warnings.write(buf, rows); }
    @Override public void read(RegistryFriendlyByteBuf buf) { joined = buf.readBoolean(); rows = Warnings.read(buf); }
    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {}

    @Override public boolean canInteractWith(EntityPlayer player) {
        if (monitor == null) return true;
        NetDevice d = monitor.monitor();
        return !monitor.isInvalid() && Containers.stillValidBlockEntity(monitor, player) && player instanceof EntityPlayerMP p && d.networks().allows(p, d.id(), Right.VIEW);
    }
    @Override public ItemStack transferStackInSlot(EntityPlayer player, int index) { return ItemStack.EMPTY; }
}
