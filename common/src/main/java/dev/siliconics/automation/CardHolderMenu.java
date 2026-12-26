package dev.siliconics.automation;

import dev.siliconics.menu.Layout;
import dev.siliconics.menu.SyncedMenu;
import java.util.function.BooleanSupplier;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** What is in a card holder. */
public final class CardHolderMenu extends SyncedMenu {
    public static final int LEFT = 8, TOP = Layout.TOP + 1, PLAYER_Y = Layout.playerY(Layout.TOP + 3 * Layout.SLOT);

    private final ItemStack holder;
    private final boolean server;

    public CardHolderMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) { this(id, inventory, ItemStack.EMPTY, false); }
    public CardHolderMenu(int id, Inventory inventory, ItemStack holder) { this(id, inventory, holder, true); }

    private CardHolderMenu(int id, Inventory inventory, ItemStack holder, boolean server) {
        super(Automation.HOLDER_MENU.get(), id, inventory);
        this.holder = holder;
        this.server = server;
        Container box = server ? CardHolder.box(player, holder) : new SimpleContainer(CardHolder.SLOTS);
        for (int i = 0; i < CardHolder.SLOTS; i++) addSlot(new In(box, i, LEFT + i % 9 * 18, TOP + i / 9 * 18, () -> !server || CardHolder.carries(player, holder)));
        playerSlots(inventory, LEFT, PLAYER_Y);
    }

    /** A slot of a holder. */
    static final class In extends Slot {
        private final BooleanSupplier there;

        In(Container box, int slot, int x, int y, BooleanSupplier there) {
            super(box, slot, x, y, Section.CONTAINER);
            this.there = there;
        }
        @Override public boolean mayPlace(ItemStack stack) { return there.getAsBoolean() && CardHolder.takes(stack); }
    }

    /** Whether a click would move a holder out from under its own slots. */
    static boolean moves(SyncedMenu menu, int slot, int button, ContainerInput input, Player who) {
        return slot >= 0 && slot < menu.slots.size() && CardHolder.is(menu.slots.get(slot).getItem())
                || input == ContainerInput.SWAP && button >= 0 && button < who.getInventory().getContainerSize() && CardHolder.is(who.getInventory().getItem(button));
    }

    @Override public void clicked(int slot, int button, ContainerInput input, Player who) {
        if (!moves(this, slot, button, input, who)) super.clicked(slot, button, input, who);
    }
    @Override public boolean stillValid(Player player) { return !server || CardHolder.carries(player, holder); }
    @Override protected void write(RegistryFriendlyByteBuf buf) {}
    @Override public void read(RegistryFriendlyByteBuf buf) {}
    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {}
}
