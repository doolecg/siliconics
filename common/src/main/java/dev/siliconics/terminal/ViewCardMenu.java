package dev.siliconics.terminal;

import dev.siliconics.mc.DataComponents;
import dev.siliconics.mc.ItemContainerContents;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.mc.Stacks;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;

/** Sets the sample items of the view filter card in a hand. Samples are copies, so nothing is used up. */
public final class ViewCardMenu extends SyncedMenu {
    public static final int WIDTH = 176, PLAYER_Y = Layout.playerY(Layout.TOP + 2 * Layout.SLOT);

    private final SimpleContainer samples = new SimpleContainer(ViewFilterCard.SAMPLES);
    private final EnumHand hand;
    private final ItemStack card;

    ViewCardMenu(int id, InventoryPlayer inventory, EnumHand hand) {
        super(Terminals.CARD_MENU.get(), id, inventory);
        this.hand = hand;
        this.card = inventory.player.getHeldItem(hand);
        NonNullList<ItemStack> items = samples.getItems();
        Stacks.getOrDefault(card, DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        for (int i = 0; i < ViewFilterCard.SAMPLES; i++) {
            addSlotToContainer(new Slot(samples, i, 8 + i % 9 * 18, Layout.TOP + 1 + i / 9 * 18) {
                @Override public boolean isItemValid(ItemStack stack) { return false; }
                @Override public boolean canTakeStack(EntityPlayer player) { return false; }
            });
        }
        playerSlots(inventory, 8, PLAYER_Y);
    }
    /** The client's copy. */
    ViewCardMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf buf) { this(id, inventory, buf.readEnum(EnumHand.class)); }

    @Override public void clicked(int slot, int button, ClickType input, EntityPlayer player) {
        if (slot < 0 || slot >= ViewFilterCard.SAMPLES) {
            super.clicked(slot, button, input, player);
            return;
        }
        if (input != ClickType.PICKUP && input != ClickType.QUICK_MOVE || !canInteractWith(player)) return;
        ItemStack held = input == ClickType.PICKUP ? getCarried() : ItemStack.EMPTY;
        set(slot, held);
    }

    private void set(int slot, ItemStack sample) {
        samples.setInventorySlotContents(slot, sample.isEmpty() ? ItemStack.EMPTY : Stacks.copyWithCount(sample, 1));
        Stacks.set(card, DataComponents.CONTAINER, ItemContainerContents.fromItems(samples.getItems()));
    }

    /** Shift-click from the inventory makes the item a sample. */
    @Override public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        ItemStack stack = inventorySlots.get(index).getStack();
        for (int i = 0; i < ViewFilterCard.SAMPLES && !stack.isEmpty(); i++) {
            ItemStack at = samples.getStackInSlot(i);
            if (Stacks.isSameItemSameComponents(at, stack)) break;
            if (at.isEmpty()) {
                set(i, stack);
                break;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override public boolean canInteractWith(EntityPlayer player) { return player.getHeldItem(hand) == card; }
    @Override protected void write(RegistryFriendlyByteBuf buf) {}
    @Override public void read(RegistryFriendlyByteBuf buf) {}
    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {}
}
