package dev.siliconics.whole;

import dev.siliconics.core.security.Right;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import dev.siliconics.network.Remote;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The cell of a reactor, what is left of it, and the energy that is drawn. */
public final class ReactorMenu extends SyncedMenu {
    public static final int WIDTH = 176, CELL_X = 34, SPENT_X = WIDTH - Layout.MARGIN - Layout.SLOT + 1, SLOT_Y = Layout.TOP + 1, STATUS_Y = Layout.TOP + Layout.GAUGE + Layout.GAP, PLAYER_Y = Layout.playerY(STATUS_Y + Layout.STATUS);

    private final @Nullable ReactorEntity reactor;
    public long stored, capacity, out, most, left, whole = 1;
    public ReactorEntity.Status status = ReactorEntity.Status.NO_CELL;

    public ReactorMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(2), null);
        extra.readBlockPos();
    }
    ReactorMenu(int id, InventoryPlayer inventory, ReactorEntity reactor) { this(id, inventory, reactor, reactor); }
    private ReactorMenu(int id, InventoryPlayer inventory, IInventory inside, @Nullable ReactorEntity reactor) {
        super(Wholes.REACTOR_MENU.get(), id, inventory);
        this.reactor = reactor;
        addSlotToContainer(new Only(inside, ReactorEntity.CELL, CELL_X, SLOT_Y) {
            @Override public boolean isItemValid(ItemStack stack) { return CellItem.left(stack) > 0 && mayChange(); }
            @Override public boolean canTakeStack(EntityPlayer who) { return mayChange(); }
        });
        addSlotToContainer(new Output(inside, ReactorEntity.SPENT, SPENT_X, SLOT_Y) {
            @Override public boolean canTakeStack(EntityPlayer who) { return mayChange(); }
        });
        playerSlots(inventory, Layout.playerX(WIDTH), PLAYER_Y);
    }

    private boolean mayChange() { return reactor == null || player instanceof EntityPlayerMP p && reactor.allows(p, Right.MANAGE); }
    @Override protected boolean seats(int slot) { return slot == ReactorEntity.CELL || super.seats(slot); }
    @Override public boolean canInteractWith(EntityPlayer player) { return reactor == null || Remote.stillValid(player, reactor.device()); }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        for (long n : new long[] {reactor.energy().stored(), reactor.energy().capacity(), reactor.out(), Wholes.REACTOR_FE.get(), CellItem.left(reactor.getStackInSlot(ReactorEntity.CELL)), Wholes.CELL_FE.get()}) buf.writeVarLong(n);
        buf.writeEnum(reactor.status());
    }
    @Override public void read(RegistryFriendlyByteBuf buf) {
        stored = buf.readVarLong(); capacity = buf.readVarLong(); out = buf.readVarLong(); most = buf.readVarLong(); left = buf.readVarLong(); whole = buf.readVarLong();
        status = buf.readEnum(ReactorEntity.Status.class);
    }
    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {}
}
