package dev.siliconics.quantum;

import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ComponentSerialization;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The parts in a cryostat whose shell is not whole, and what the shell lacks. */
public final class CryostatMenu extends SyncedMenu {
    public static final int QPU_X = 8, DRIVES_X = 44, SLOT_Y = Layout.TOP + Layout.LINE + 1, COIL_Y = SLOT_Y - 1 + Layout.SLOT + Layout.GAP, NOTE_Y = COIL_Y + 12 + Layout.GAP,
            PLAYER_Y = Layout.playerY(NOTE_Y + Layout.note(2));

    private final @Nullable Cryostat cryostat;
    private int labelled;

    public double kelvin = Cryostat.WARM;
    /** What the shell lacks, or nothing while it is not known. */
    public Component fault = Component.empty();

    public CryostatMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(Cryostat.WORLDS), null);
        extra.readBlockPos();
    }
    CryostatMenu(int id, InventoryPlayer inventory, Cryostat cryostat) { this(id, inventory, cryostat, cryostat); }

    private CryostatMenu(int id, InventoryPlayer inventory, IInventory held, @Nullable Cryostat cryostat) {
        super(Quantum.CRYOSTAT_MENU.get(), id, inventory);
        this.cryostat = cryostat;
        for (int i = 0; i < Cryostat.WORLDS; i++) addSlotToContainer(new Held(held, i, i == Cryostat.QPU ? QPU_X : DRIVES_X + (i - Cryostat.DRIVES) * 18, SLOT_Y));
        playerSlots(inventory, 8, PLAYER_Y);
    }

    private final class Held extends Slot {
        private final IInventory from;
        Held(IInventory from, int index, int x, int y) { super(from, index, x, y); this.from = from; }
        @Override public boolean isItemValid(ItemStack stack) { return mayChange() && (cryostat == null || from.isItemValidForSlot(getSlotIndex(), stack)); }
        @Override public boolean canTakeStack(EntityPlayer who) { return mayChange(); }
        @Override public int getSlotStackLimit() { return 1; }
        @Override public int getItemStackLimit(ItemStack stack) { return 1; }
    }

    private boolean mayChange() { return cryostat == null || player instanceof EntityPlayerMP p && cryostat.allows(p, Right.MANAGE); }

    @Override public boolean canInteractWith(EntityPlayer player) { return cryostat == null || cryostat.isUsableByPlayer(player); }

    @Override public void detectAndSendChanges() {
        if (cryostat != null && labelled++ % 20 == 0) cryostat.label();
        super.detectAndSendChanges();
    }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        buf.writeDouble(Math.round(cryostat.temperature() * 100) / 100.0);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buf, cryostat.fault() == null ? Component.empty() : cryostat.fault().text());
    }

    @Override public void read(RegistryFriendlyByteBuf buf) {
        kelvin = buf.readDouble();
        fault = ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buf);
    }

    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {}
}
