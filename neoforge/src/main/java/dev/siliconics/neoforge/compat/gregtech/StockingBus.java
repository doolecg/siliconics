package dev.siliconics.neoforge.compat.gregtech;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.transfer.item.CustomItemStackHandler;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Owned;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/** An input bus that shows a multiblock items as they lie in storage. */
public final class StockingBus extends ItemBusPartMachine implements DeviceHost, Owned, Stock.Part {
    @SaveField
    private final Stock stock;

    public StockingBus(BlockEntityCreationInfo info) {
        super(info, GTValues.EV, IO.IN, new NotifiableItemStackHandler(Stock.SLOTS, IO.IN, IO.NONE, size -> new View()));
        stock = new Stock(this, "stocking_bus", false);
        ((View) getInventory().storage).stock = stock;
    }

    /** The slots as recipes see them. Nothing is in them that is not in storage, so there is nothing to save, sync or drop. */
    private static final class View extends CustomItemStackHandler {
        private @Nullable Stock stock;

        @Override public int getSlots() { return Stock.SLOTS; }
        @Override public ItemStack getStackInSlot(int slot) { return stock == null ? ItemStack.EMPTY : stock.item(slot); }
        @Override public void setStackInSlot(int slot, ItemStack stack) {}
        @Override public void setStackInSlotNoCallback(int slot, ItemStack stack) {}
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
        @Override public void dropInventoryInWorld(Level level, BlockPos pos) {}
        @Override public CompoundTag serializeNBT(HolderLookup.Provider registries) { return new CompoundTag(); }
        @Override public void deserializeNBT(HolderLookup.Provider registries, CompoundTag tag) {}
    }

    @Override public Stock stock() { return stock; }
    @Override public boolean apart() { return isDistinct(); }
    @Override public void stocked() { getInventory().onContentsChanged(); }
    @Override public void setDistinct(boolean distinct) {
        super.setDistinct(distinct);
        if (!isRemote()) stock.regroup();
    }
    @Override public void addedToController(MultiblockControllerMachine controller, String name) {
        super.addedToController(controller, name);
        stock.wake(1);
    }
    @Override public void removedFromController(MultiblockControllerMachine controller) {
        super.removedFromController(controller);
        stock.wake(1);
    }

    // ------------------------------------------------------------------ the network
    @Override public void devices(Consumer<NetDevice> seen) { seen.accept(stock); }
    @Override public @Nullable NetDevice deviceAt(Direction side, double y) { return side == getFrontFacing() ? stock : null; }
    @Override public Direction port() { return getFrontFacing(); }
    @Override public @Nullable UUID owner() { return getOwnerUUID(); }
    @Override public void owner(UUID owner) { setOwnerUUID(owner); }
    @Override public void onLoad() {
        super.onLoad();
        Networks.arrive(this);
    }
    @Override public void onUnload() {
        stock.quit();
        Networks.leave(this);
        super.onUnload();
    }
    @Override public void onMachineDestroyed() {
        stock.broken();
        super.onMachineDestroyed();
    }
    @Override public void onRotated(Direction before, Direction now) {
        super.onRotated(before, now);
        stock.turned();
    }

    // ------------------------------------------------------------------ what a plain bus does and this one does not
    @Override protected void updateInventorySubscription(Direction front) {}
    @Override public boolean swapIO() { return false; }

    @Override public boolean shouldOpenUI(Player player, InteractionHand hand, BlockHitResult hit) { return stock.mayOpen(player); }
    @Override public void buildMainUI(ParentWidget<?> main, PosGuiData data, PanelSyncManager sync, UISettings settings) { StockWindow.fill(main, sync, data.getPlayer(), stock); }
}
