package dev.siliconics.mc;

import java.util.AbstractList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

/** The stacks of a container as a list, which this version does not hand out. */
public final class SlotList {
    private SlotList() {}

    /** A view: what is set in it is set in the container. */
    public static NonNullList<ItemStack> items(SimpleContainer of) {
        List<ItemStack> view = new AbstractList<>() {
            @Override public ItemStack get(int slot) { return of.getItem(slot); }
            @Override public ItemStack set(int slot, ItemStack stack) {
                ItemStack was = of.getItem(slot);
                of.setItem(slot, stack);
                return was;
            }
            @Override public int size() { return of.getContainerSize(); }
            @Override public void clear() { of.clearContent(); }
        };
        return new NonNullList<>(view, ItemStack.EMPTY) {};
    }
}
