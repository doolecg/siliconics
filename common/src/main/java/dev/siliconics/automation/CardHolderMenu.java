package dev.siliconics.automation;

import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.SimpleContainer;
import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import java.util.function.BooleanSupplier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.Slot;
import net.minecraft.item.ItemStack;

/** What is in a card holder. */
public final class CardHolderMenu extends SyncedMenu {
    public static final int LEFT = 8, TOP = Layout.TOP + 1, PLAYER_Y = Layout.playerY(Layout.TOP + 3 * Layout.SLOT);

    private final ItemStack holder;
    private final boolean server;

    public CardHolderMenu(int id, InventoryPlayer inventory, RegistryFriendlyByteBuf extra) { this(id, inventory, ItemStack.EMPTY, false); }
    public CardHolderMenu(int id, InventoryPlayer inventory, ItemStack holder) { this(id, inventory, holder, true); }

    private CardHolderMenu(int id, InventoryPlayer inventory, ItemStack holder, boolean server) {
        super(Automation.HOLDER_MENU.get(), id, inventory);
        this.holder = holder;
        this.server = server;
        IInventory box = server ? CardHolder.box(player, holder) : new SimpleContainer(CardHolder.SLOTS);
        for (int i = 0; i < CardHolder.SLOTS; i++) addSlotToContainer(new In(box, i, LEFT + i % 9 * 18, TOP + i / 9 * 18, () -> !server || CardHolder.carries(player, holder)));
        playerSlots(inventory, LEFT, PLAYER_Y);
    }

    /** A slot of a holder. */
    static final class In extends Slot {
        private final BooleanSupplier there;

        In(IInventory box, int slot, int x, int y, BooleanSupplier there) {
            super(box, slot, x, y);
            this.there = there;
        }
        @Override public boolean isItemValid(ItemStack stack) { return there.getAsBoolean() && CardHolder.takes(stack); }
    }

    /** Whether a click would move a holder out from under its own slots. */
    static boolean moves(SyncedMenu menu, int slot, int button, ClickType input, EntityPlayer who) {
        return slot >= 0 && slot < menu.inventorySlots.size() && CardHolder.is(menu.inventorySlots.get(slot).getStack())
                || input == ClickType.SWAP && button >= 0 && button < who.inventory.getSizeInventory() && CardHolder.is(who.inventory.getStackInSlot(button));
    }

    @Override public void clicked(int slot, int button, ClickType input, EntityPlayer who) {
        if (!moves(this, slot, button, input, who)) super.clicked(slot, button, input, who);
    }
    @Override public boolean canInteractWith(EntityPlayer player) { return !server || CardHolder.carries(player, holder); }
    @Override protected void write(RegistryFriendlyByteBuf buf) {}
    @Override public void read(RegistryFriendlyByteBuf buf) {}
    @Override protected void action(EntityPlayerMP player, int action, RegistryFriendlyByteBuf buf) {}
}
