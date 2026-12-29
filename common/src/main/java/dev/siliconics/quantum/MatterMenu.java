package dev.siliconics.quantum;

import dev.siliconics.core.security.Right;
import dev.siliconics.mc.MenuType;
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

/** The inside of a matter condenser, scanner or replicator: its slots, one bar and one line. */
public final class MatterMenu extends SyncedMenu {
    public static final int EJECT = 0;
    public static final int WIDTH = 176, SLOT_Y = Layout.TOP + 12, OUTPUT_X = 134, STATUS_Y = Layout.TOP + 40 + Layout.GAP, PLAYER_Y = Layout.playerY(STATUS_Y + Layout.STATUS);

    private final @Nullable MatterMachine machine;
    /** Whether the machine takes things into itself that a button can give back. */
    public final boolean keeps;

    public MatterMachine.Status status = MatterMachine.Status.IDLE;
    public double progress;
    /** What the machine has taken in: items in a scanner, pellets in a replicator, counted items in a condenser. */
    public long held, needed;

    private MatterMenu(MenuType<MatterMenu> type, int id, InventoryPlayer inventory, @Nullable MatterMachine machine, boolean keeps, int... slotsAt) {
        super(type, id, inventory);
        this.machine = machine;
        this.keeps = keeps;
        IInventory slots = machine == null ? new SimpleContainer(slotsAt.length + 1) : machine;
        for (int i = 0; i < slotsAt.length; i++) addSlotToContainer(new Guarded(slots, i, slotsAt[i]));
        addSlotToContainer(new Guarded(slots, slotsAt.length, OUTPUT_X) {
            @Override public boolean isItemValid(ItemStack stack) { return false; }
        });
        upgradeSlots(machine, WIDTH, true);
        sides(machine);
        playerSlots(inventory, 8, PLAYER_Y);
    }

    private static @Nullable MatterMachine none(RegistryFriendlyByteBuf extra) { extra.readBlockPos(); return null; }

    static MatterMenu condenser(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) { return new MatterMenu(Quantum.CONDENSER_MENU.get(), id, inventory, none(extra), false, 26); }
    static MatterMenu scanner(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) { return new MatterMenu(Quantum.SCANNER_MENU.get(), id, inventory, none(extra), true, 26, 44); }
    static MatterMenu replicator(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) { return new MatterMenu(Quantum.REPLICATOR_MENU.get(), id, inventory, none(extra), true, 26, 44); }
    static MatterMenu condenser(int id, InventoryPlayer inventory, Condenser machine) { return new MatterMenu(Quantum.CONDENSER_MENU.get(), id, inventory, machine, false, 26); }
    static MatterMenu scanner(int id, InventoryPlayer inventory, Scanner machine) { return new MatterMenu(Quantum.SCANNER_MENU.get(), id, inventory, machine, true, 26, 44); }
    static MatterMenu replicator(int id, InventoryPlayer inventory, Replicator machine) { return new MatterMenu(Quantum.REPLICATOR_MENU.get(), id, inventory, machine, true, 26, 44); }

    private class Guarded extends Slot {
        Guarded(IInventory from, int index, int x) { super(from, index, x, SLOT_Y); }
        @Override public boolean isItemValid(ItemStack stack) { return allows(Right.INSERT) && (machine == null || machine.isItemValidForSlot(getSlotIndex(), stack)); }
        @Override public boolean canTakeStack(EntityPlayer who) { return allows(Right.TAKE); }
    }

    private boolean allows(Right right) { return machine == null || player instanceof EntityPlayerMP p && machine.allows(p, right); }

    @Override public boolean canInteractWith(EntityPlayer player) { return machine == null || machine.isUsableByPlayer(player); }

    /** Server side: what pressing a button does, after checking the right of the player. */
    public void act(EntityPlayerMP player, int action) {
        if (action != EJECT || machine == null || !(player instanceof EntityPlayerMP p) || !machine.allows(p, Right.TAKE)) return;
        machine.eject(p);
        syncSoon();
    }

    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) { act(player, action); }

    @Override protected void write(RegistryFriendlyByteBuf buf) {
        buf.writeEnum(machine.status());
        buf.writeDouble(Math.round(machine.progress() * 100) / 100.0);
        long have = 0, need = 0;
        if (machine instanceof Condenser c) {
            have = c.crushed();
            need = Quantum.PER_PELLET.get();
        } else if (machine instanceof Scanner s) {
            have = s.held().getCount();
            need = Quantum.SCAN_ITEMS.get();
        } else if (machine instanceof Replicator r) {
            have = r.heldPellets();
            need = r.cost() == null ? 0 : r.cost().pellets();
        }
        buf.writeVarLong(have);
        buf.writeVarLong(need);
    }

    @Override public void read(RegistryFriendlyByteBuf buf) {
        status = buf.readEnum(MatterMachine.Status.class);
        progress = buf.readDouble();
        held = buf.readVarLong();
        needed = buf.readVarLong();
    }
}
