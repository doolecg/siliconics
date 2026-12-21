package dev.siliconics.automation;

import dev.siliconics.core.security.Right;
import dev.siliconics.menu.SyncedMenu;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** The nine recipe stick slots of a fabricator. */
public final class FabricatorMenu extends SyncedMenu {
    /** Where the grid of sticks starts in the window. */
    public static final int LEFT = 62, TOP = 24;

    private final @Nullable Fabricator fabricator;

    public FabricatorMenu(int id, Inventory inventory, RegistryFriendlyByteBuf extra) {
        this(id, inventory, new SimpleContainer(Fabricator.STICKS), null);
        extra.readBlockPos();
    }
    public FabricatorMenu(int id, Inventory inventory, Fabricator fabricator) { this(id, inventory, fabricator.sticks(), fabricator); }

    private FabricatorMenu(int id, Inventory inventory, Container sticks, @Nullable Fabricator fabricator) {
        super(Automation.FABRICATOR_MENU.get(), id, inventory);
        this.fabricator = fabricator;
        for (int i = 0; i < Fabricator.STICKS; i++) {
            addSlot(new Slot(sticks, i, LEFT + i % 3 * 18 + 1, TOP + i / 3 * 18 + 1, Slot.Section.CONTAINER) {
                @Override public boolean mayPlace(ItemStack stack) { return mayChange() && RecipeStick.read(stack) != null; }
                @Override public boolean mayPickup(Player who) { return mayChange(); }
                @Override public int getMaxStackSize() { return 1; }
            });
        }
        playerSlots(inventory, 8, TOP + 66);
    }

    private boolean mayChange() { return fabricator == null || player instanceof ServerPlayer p && fabricator.allows(p, Right.MANAGE); }

    @Override public ItemStack quickMoveStack(Player who, int index) { return mayChange() ? super.quickMoveStack(who, index) : ItemStack.EMPTY; }
    @Override public boolean stillValid(Player player) {
        return fabricator == null || !fabricator.isRemoved() && player.isWithinBlockInteractionRange(fabricator.getBlockPos(), 4);
    }
    @Override protected void write(RegistryFriendlyByteBuf buf) {}
    @Override public void read(RegistryFriendlyByteBuf buf) {}
    @Override protected void action(ServerPlayer player, int action, RegistryFriendlyByteBuf buf) {}
}
