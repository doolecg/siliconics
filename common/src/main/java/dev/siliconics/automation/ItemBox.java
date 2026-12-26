package dev.siliconics.automation;

import java.util.function.Supplier;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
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
        ItemContainerContents has = now.get(type.get());
        if (now != seenOn || has != seen) {
            seenOn = now;
            seen = has;
            items.clear();
            if (has != null) has.copyInto(items);
        }
        return items;
    }

    @Override public int getContainerSize() { return items.size(); }
    @Override public boolean isEmpty() { return items().stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int slot) { return items().get(slot); }
    @Override public ItemStack removeItem(int slot, int count) {
        ItemStack out = items().get(slot).split(count);
        if (!out.isEmpty()) setChanged();
        return out;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) {
        ItemStack out = items().get(slot);
        items.set(slot, ItemStack.EMPTY);
        setChanged();
        return out;
    }
    @Override public void setItem(int slot, ItemStack stack) {
        items().set(slot, stack);
        setChanged();
    }
    @Override public void setChanged() {
        // An item that left its place keeps what it had: writing here would copy it onto another.
        if (seenOn.isEmpty() || seenOn != of.get()) return;
        if (items.stream().allMatch(ItemStack::isEmpty)) seenOn.remove(type.get());
        else seenOn.set(type.get(), ItemContainerContents.fromItems(items));
        seen = seenOn.get(type.get());
        changed.run();
    }
    @Override public boolean stillValid(Player player) { return true; }
    @Override public void clearContent() {
        items().clear();
        setChanged();
    }
}
