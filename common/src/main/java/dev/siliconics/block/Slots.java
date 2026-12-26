package dev.siliconics.block;

import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;

/** The slots of a machine or a device as the game's container. Whoever has them says what a change means in {@link #setChanged}. */
public interface Slots extends Container {
    NonNullList<ItemStack> slots();

    @Override default int getContainerSize() { return slots().size(); }
    @Override default boolean isEmpty() {
        for (ItemStack stack : slots()) if (!stack.isEmpty()) return false;
        return true;
    }
    @Override default ItemStack getItem(int slot) { return slots().get(slot); }
    @Override default ItemStack removeItem(int slot, int count) {
        ItemStack out = ContainerHelper.removeItem(slots(), slot, count);
        if (!out.isEmpty()) setChanged();
        return out;
    }
    @Override default ItemStack removeItemNoUpdate(int slot) { return ContainerHelper.takeItem(slots(), slot); }
    @Override default void setItem(int slot, ItemStack stack) { slots().set(slot, stack); setChanged(); }
    @Override default void clearContent() { slots().clear(); setChanged(); }
}
