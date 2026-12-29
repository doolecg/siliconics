package dev.siliconics.block;

import dev.siliconics.mc.Container;
import dev.siliconics.mc.ContainerHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;

/** The slots of a machine or a device as the game's container. Whoever has them says what a change means in {@link #setChanged}. */
public interface Slots extends Container {
    NonNullList<ItemStack> slots();

    @Override default int getSizeInventory() { return slots().size(); }
    @Override default boolean isEmpty() {
        for (ItemStack stack : slots()) if (!stack.isEmpty()) return false;
        return true;
    }
    @Override default ItemStack getStackInSlot(int slot) { return slots().get(slot); }
    @Override default ItemStack decrStackSize(int slot, int count) {
        ItemStack out = ContainerHelper.removeItem(slots(), slot, count);
        if (!out.isEmpty()) markDirty();
        return out;
    }
    @Override default ItemStack removeStackFromSlot(int slot) { return ContainerHelper.takeItem(slots(), slot); }
    @Override default void setInventorySlotContents(int slot, ItemStack stack) { slots().set(slot, stack); markDirty(); }
    @Override default void clear() { slots().clear(); markDirty(); }
}
