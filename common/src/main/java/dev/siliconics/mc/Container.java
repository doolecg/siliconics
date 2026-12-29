package dev.siliconics.mc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;

/** An inventory with what 1.12.2 also asks for already answered. */
public interface Container extends IInventory {
    @Override default int getInventoryStackLimit() { return 64; }
    @Override default boolean isUsableByPlayer(EntityPlayer player) { return true; }
    @Override default boolean isItemValidForSlot(int slot, ItemStack stack) { return true; }
    @Override default void openInventory(EntityPlayer player) {}
    @Override default void closeInventory(EntityPlayer player) {}
    @Override default int getField(int id) { return 0; }
    @Override default void setField(int id, int value) {}
    @Override default int getFieldCount() { return 0; }
    @Override default String getName() { return "siliconics.container"; }
    @Override default boolean hasCustomName() { return false; }
    @Override default ITextComponent getDisplayName() { return new TextComponentTranslation(getName()); }
}
