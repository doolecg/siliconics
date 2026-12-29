package dev.siliconics.mc;

import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;

/** A plain inventory of so many slots. */
public class SimpleContainer implements Container {
    private final NonNullList<ItemStack> items;
    public SimpleContainer(int size) { items = NonNullList.withSize(size, ItemStack.EMPTY); }
    public NonNullList<ItemStack> getItems() { return items; }
    @Override public int getSizeInventory() { return items.size(); }
    @Override public boolean isEmpty() { for (ItemStack s : items) if (!s.isEmpty()) return false; return true; }
    @Override public ItemStack getStackInSlot(int slot) { return slot >= 0 && slot < items.size() ? items.get(slot) : ItemStack.EMPTY; }
    @Override public ItemStack decrStackSize(int slot, int count) {
        ItemStack out = ContainerHelper.removeItem(items, slot, count);
        if (!out.isEmpty()) markDirty();
        return out;
    }
    @Override public ItemStack removeStackFromSlot(int slot) { return ContainerHelper.takeItem(items, slot); }
    @Override public void setInventorySlotContents(int slot, ItemStack stack) {
        items.set(slot, stack);
        if (!stack.isEmpty()) stack.setCount(Math.min(stack.getCount(), Containers.maxStackSize(this, stack)));
        markDirty();
    }
    @Override public void markDirty() {}
    @Override public void clear() { items.clear(); markDirty(); }
}
