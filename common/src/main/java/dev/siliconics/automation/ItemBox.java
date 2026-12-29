package dev.siliconics.automation;

import dev.siliconics.mc.Container;
import dev.siliconics.mc.DataComponentType;
import dev.siliconics.mc.ItemContainerContents;
import dev.siliconics.mc.Stacks;
import java.util.function.Supplier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import org.jspecify.annotations.Nullable;

/** Things kept on another item, such as the modules of a card, as slots. Reads the item again whenever it changed under it. */
final class ItemBox implements Container {
    private final Supplier<ItemStack> of;
    private final Supplier<DataComponentType<ItemContainerContents>> type;
    private final Runnable changed;
    private final NonNullList<ItemStack> items;
    private ItemStack seenOn = ItemStack.EMPTY;
    private @Nullable ItemContainerContents seen;

    /** @param of the item that holds the things, or an empty stack while there is none */
    ItemBox(Supplier<ItemStack> of, Supplier<DataComponentType<ItemContainerContents>> type, int size, Runnable changed) {
        this.of = of;
        this.type = type;
        this.changed = changed;
        this.items = NonNullList.withSize(size, ItemStack.EMPTY);
    }

    private NonNullList<ItemStack> items() {
        ItemStack now = of.get();
        ItemContainerContents has = Stacks.get(now, type.get());
        if (now != seenOn || has != seen) {
            seenOn = now;
            seen = has;
            items.clear();
            if (has != null) has.copyInto(items);
        }
        return items;
    }

    @Override public int getSizeInventory() { return items.size(); }
    @Override public boolean isEmpty() { return items().stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getStackInSlot(int slot) { return items().get(slot); }
    @Override public ItemStack decrStackSize(int slot, int count) {
        ItemStack out = items().get(slot).splitStack(count);
        if (!out.isEmpty()) markDirty();
        return out;
    }
    @Override public ItemStack removeStackFromSlot(int slot) {
        ItemStack out = items().get(slot);
        items.set(slot, ItemStack.EMPTY);
        markDirty();
        return out;
    }
    @Override public void setInventorySlotContents(int slot, ItemStack stack) {
        items().set(slot, stack);
        markDirty();
    }
    @Override public void markDirty() {
        // An item that left its place keeps what it had: writing here would copy it onto another.
        if (seenOn.isEmpty() || seenOn != of.get()) return;
        if (items.stream().allMatch(ItemStack::isEmpty)) Stacks.remove(seenOn, type.get());
        else Stacks.set(seenOn, type.get(), ItemContainerContents.fromItems(items));
        seen = Stacks.get(seenOn, type.get());
        changed.run();
    }
    @Override public boolean isUsableByPlayer(EntityPlayer player) { return true; }
    @Override public void clear() {
        items().clear();
        markDirty();
    }
}
