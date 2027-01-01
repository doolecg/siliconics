package dev.siliconics.mc;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** The stacks a recipe is asked about. This version wants a container, so this is one that cannot be changed. */
public interface RecipeInput extends Container {
    int size();

    @Override default int getContainerSize() { return size(); }
    @Override default boolean isEmpty() {
        for (int i = 0; i < size(); i++) if (!getItem(i).isEmpty()) return false;
        return true;
    }
    @Override default ItemStack removeItem(int slot, int count) { return ItemStack.EMPTY; }
    @Override default ItemStack removeItemNoUpdate(int slot) { return ItemStack.EMPTY; }
    @Override default void setItem(int slot, ItemStack stack) { throw new UnsupportedOperationException("A recipe input does not change"); }
    @Override default void setChanged() {}
    @Override default boolean stillValid(Player player) { return false; }
    @Override default void clearContent() { throw new UnsupportedOperationException("A recipe input does not change"); }
}
