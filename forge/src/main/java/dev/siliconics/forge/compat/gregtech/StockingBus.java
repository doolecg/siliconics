package dev.siliconics.forge.compat.gregtech;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.gui.fancy.ConfiguratorPanel;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.transfer.item.CustomItemStackHandler;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import dev.siliconics.network.Networks;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** An input bus that shows a multiblock items as they lie in storage. */
public final class StockingBus extends ItemBusPartMachine implements Stock.Part {
    private final Stock stock;

    public StockingBus(IMachineBlockEntity holder) {
        super(holder, GTValues.EV, IO.IN);
        stock = new Stock(this, "stocking_bus", false);
        ((View) getInventory().storage).stock = stock;
    }
    @Override protected NotifiableItemStackHandler createInventory(Object... args) {
        return new NotifiableItemStackHandler(this, Stock.SLOTS, IO.IN, IO.NONE, size -> new View());
    }

    /** The slots as recipes see them. Nothing is in them that is not in storage, so there is nothing to save, sync or drop. */
    private static final class View extends CustomItemStackHandler {
        private @Nullable Stock stock;

        @Override public int getSlots() { return Stock.SLOTS; }
        @Override public ItemStack getStackInSlot(int slot) { return stock == null ? ItemStack.EMPTY : stock.item(slot); }
        @Override public void setStackInSlot(int slot, ItemStack stack) {}
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (stock == null) return ItemStack.EMPTY;
            ItemStack shown = stock.item(slot);
            int got = shown.isEmpty() ? 0 : stock.take(slot, amount, !simulate);
            return got <= 0 ? ItemStack.EMPTY : shown.copyWithCount(got);
        }
        @Override public int getSlotLimit(int slot) { return Integer.MAX_VALUE; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return false; }
        @Override public void clear() {}
        @Override public CompoundTag serializeNBT() { return new CompoundTag(); }
        @Override public void deserializeNBT(CompoundTag tag) {}
    }

    @Override public Stock stock() { return stock; }
    @Override public boolean apart() { return isDistinct(); }
    @Override public void stocked() { getInventory().onContentsChanged(); }
    @Override public void setDistinct(boolean distinct) {
        super.setDistinct(distinct);
        if (!isRemote()) stock.regroup();
    }
    @Override public void addedToController(IMultiController controller) {
        super.addedToController(controller);
        stock.again();
    }
    @Override public void removedFromController(IMultiController controller) {
        super.removedFromController(controller);
        stock.again();
    }

    // ------------------------------------------------------------------ the network
    @Override public void onLoad() {
        super.onLoad();
        Networks.arrive(getHolder().getSelf());
    }
    @Override public void onUnload() {
        stock.quit();
        Networks.leave(getHolder().getSelf());
        super.onUnload();
    }
    @Override public void onMachineRemoved() {
        stock.broken();
        // Not what the plain part does as well: it would drop the things it shows, which are still in storage.
        if (!ConfigHolder.INSTANCE.machines.ghostCircuit) clearInventory(getCircuitInventory().storage);
    }
    @Override public void onRotated(Direction before, Direction now) {
        super.onRotated(before, now);
        stock.turned();
    }
    @Override public void saveCustomPersistedData(CompoundTag tag, boolean forDrop) {
        super.saveCustomPersistedData(tag, forDrop);
        if (!forDrop) stock.save(tag);
    }
    @Override public void loadCustomPersistedData(CompoundTag tag) {
        super.loadCustomPersistedData(tag);
        stock.load(tag);
    }

    // ------------------------------------------------------------------ what a plain bus does and this one does not
    @Override protected void updateInventorySubscription(Direction front) {}
    @Override public boolean swapIO() { return false; }

    @Override public boolean shouldOpenUI(Player player, InteractionHand hand, BlockHitResult hit) { return stock.mayOpen(player); }
    @Override public void attachConfigurators(ConfiguratorPanel panel) {
        super.attachConfigurators(panel);
        panel.attachConfigurators(StockWindow.auto(stock, panel));
    }
    @Override public Widget createUIWidget() { return StockWindow.of(stock); }
}
