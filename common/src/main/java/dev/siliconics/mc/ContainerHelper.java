package dev.siliconics.mc;

import java.util.List;
import net.minecraft.inventory.ItemStackHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.NonNullList;

public final class ContainerHelper {
    private ContainerHelper() {}
    public static ItemStack removeItem(List<ItemStack> items, int slot, int count) { return slot >= 0 && slot < items.size() && !items.get(slot).isEmpty() && count > 0 ? items.get(slot).splitStack(count) : ItemStack.EMPTY; }
    public static ItemStack takeItem(List<ItemStack> items, int slot) { return slot >= 0 && slot < items.size() ? items.set(slot, ItemStack.EMPTY) : ItemStack.EMPTY; }
    public static NBTTagCompound saveAllItems(NBTTagCompound tag, NonNullList<ItemStack> items, boolean evenEmpty, HolderLookup.Provider registries) { return ItemStackHelper.saveAllItems(tag, items, evenEmpty); }
    public static void loadAllItems(NBTTagCompound tag, NonNullList<ItemStack> items, HolderLookup.Provider registries) { ItemStackHelper.loadAllItems(tag, items); }
}
