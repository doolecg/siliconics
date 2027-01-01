package dev.siliconics.neoforge.compat.gregtech;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.transfer.fluid.CustomFluidTank;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Owned;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/** An input hatch that shows a multiblock fluids as they lie in storage. */
public final class StockingHatch extends FluidHatchPartMachine implements DeviceHost, Owned, Stock.Part {
    @SaveField
    private final Stock stock;

    public StockingHatch(BlockEntityCreationInfo info) {
        super(info, GTValues.EV, IO.IN, new NotifiableFluidTank(IntStream.range(0, Stock.SLOTS).<CustomFluidTank>mapToObj(View::new).toList(), IO.IN, IO.NONE));
        stock = new Stock(this, "stocking_hatch", true);
        for (CustomFluidTank t : tank.getStorages()) ((View) t).stock = stock;
    }

    /** One tank as recipes see it. Nothing is in it that is not in storage, so there is nothing to save or sync. */
    private static final class View extends CustomFluidTank {
        private final int slot;
        private @Nullable Stock stock;

        View(int slot) {
            super(0);
            this.slot = slot;
        }
        @Override public FluidStack getFluid() { return stock == null ? FluidStack.EMPTY : stock.fluid(slot); }
        @Override public int getFluidAmount() { return getFluid().getAmount(); }
        @Override public boolean isEmpty() { return getFluid().isEmpty(); }
        @Override public void setFluid(FluidStack stack) {}
        @Override public int fill(FluidStack resource, FluidAction action) { return 0; }
        @Override public FluidStack drain(int most, FluidAction action) {
            FluidStack shown = getFluid();
            int got = shown.isEmpty() ? 0 : stock.take(slot, most, action.execute());
            return got <= 0 ? FluidStack.EMPTY : shown.copyWithAmount(got);
        }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.isSameFluidSameComponents(resource, getFluid()) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
        }
        @Override public CompoundTag serializeNBT(HolderLookup.Provider registries) { return new CompoundTag(); }
        @Override public void deserializeNBT(HolderLookup.Provider registries, CompoundTag tag) {}
    }

    @Override public Stock stock() { return stock; }
    @Override public boolean apart() { return false; }
    @Override public void stocked() { tank.onContentsChanged(); }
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

    // ------------------------------------------------------------------ what a plain hatch does and this one does not
    @Override protected void updateTankSubscription(Direction front) {}
    @Override public boolean swapIO() { return false; }

    @Override public boolean shouldOpenUI(Player player, InteractionHand hand, BlockHitResult hit) { return stock.mayOpen(player); }
    @Override public void buildMainUI(ParentWidget<?> main, PosGuiData data, PanelSyncManager sync, UISettings settings) { StockWindow.fill(main, sync, data.getPlayer(), stock); }
}
