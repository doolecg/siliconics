package dev.siliconics.making;

import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.MenuType;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.menu.SyncedMenu;
import java.util.function.Predicate;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The menu of a machine with slots and an energy buffer. */
public abstract class MachineMenu extends SyncedMenu {
    private final IInventory inside;
    /** Null on the client, which only shows what the server says. */
    private final @Nullable MachineEntity machine;

    public long stored, capacity;

    protected MachineMenu(MenuType<?> type, int id, InventoryPlayer inventory, IInventory inside, @Nullable MachineEntity machine) {
        super(type, id, inventory);
        this.inside = inside;
        this.machine = machine;
    }

    protected final boolean may(Right right) { return machine == null || player instanceof EntityPlayerMP p && machine.allows(p, right); }

    protected final void machineSlot(int index, int x, int y, Predicate<ItemStack> takes) {
        addSlotToContainer(new Slot(inside, index, x, y) {
            @Override public boolean isItemValid(ItemStack stack) { return takes.test(stack) && may(Right.INSERT); }
            @Override public boolean canTakeStack(EntityPlayer who) { return may(Right.TAKE); }
        });
    }

    @Override public boolean canInteractWith(EntityPlayer player) { return inside.isUsableByPlayer(player); }
    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {}
}
