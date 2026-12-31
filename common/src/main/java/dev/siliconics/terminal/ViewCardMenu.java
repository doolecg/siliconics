package dev.siliconics.terminal;

import dev.siliconics.Keys;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/** Sets the sample items of the view filter card in a hand. Samples are copies, so nothing is used up. */
public final class ViewCardMenu extends SyncedMenu {
    public static final int WIDTH = 176, PLAYER_Y = Layout.playerY(Layout.TOP + 2 * Layout.SLOT);

    private final SimpleContainer samples = new SimpleContainer(ViewFilterCard.SAMPLES);
    private final InteractionHand hand;
    private final ItemStack card;

    ViewCardMenu(int id, Inventory inventory, InteractionHand hand) {
        super(Terminals.CARD_MENU.get(), id, inventory);
        this.hand = hand;
        this.card = inventory.player.getItemInHand(hand);
        NonNullList<ItemStack> items = samples.getItems();
        card.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        for (int i = 0; i < ViewFilterCard.SAMPLES; i++) {
            addSlot(new Slot(samples, i, 8 + i % 9 * 18, Layout.TOP + 1 + i / 9 * 18, Slot.Section.CONTAINER) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }
                @Override public boolean mayPickup(Player player) { return false; }
            });
        }
        playerSlots(inventory, 8, PLAYER_Y);
    }
    /** The client's copy. */
    ViewCardMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) { this(id, inventory, buf.readEnum(InteractionHand.class)); }

    @Override public void clicked(int slot, int button, ContainerInput input, Player player) {
        if (slot < 0 || slot >= ViewFilterCard.SAMPLES) {
            super.clicked(slot, button, input, player);
            return;
        }
        if (input != ContainerInput.PICKUP && input != ContainerInput.QUICK_MOVE || !stillValid(player)) return;
        ItemStack held = input == ContainerInput.PICKUP ? getCarried() : ItemStack.EMPTY;
        set(slot, held);
    }

    private void set(int slot, ItemStack sample) {
        if (!sample.isEmpty() && !Keys.in(player.registryAccess()).fitsSample(sample)) return;
        samples.setItem(slot, sample.isEmpty() ? ItemStack.EMPTY : sample.copyWithCount(1));
        card.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(samples.getItems()));
    }

    /** Shift-click from the inventory makes the item a sample. */
    @Override public ItemStack quickMoveStack(Player player, int index) {
        ItemStack stack = slots.get(index).getItem();
        for (int i = 0; i < ViewFilterCard.SAMPLES && !stack.isEmpty(); i++) {
            ItemStack at = samples.getItem(i);
            if (ItemStack.isSameItemSameComponents(at, stack)) break;
            if (at.isEmpty()) {
                set(i, stack);
                break;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override public boolean stillValid(Player player) { return player.getItemInHand(hand) == card; }
    @Override protected void write(RegistryFriendlyByteBuf buf) {}
    @Override public void read(RegistryFriendlyByteBuf buf) {}
    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {}
}
