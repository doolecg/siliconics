package dev.siliconics.forge.compat.gregtech;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.gui.fancy.ConfiguratorPanel;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.trait.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.transfer.fluid.CustomFluidTank;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.lowdragmc.lowdraglib.gui.widget.Widget;
import dev.siliconics.network.Networks;
import java.util.stream.IntStream;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/** An input hatch that shows a multiblock fluids as they lie in storage. */
public final class StockingHatch extends FluidHatchPartMachine implements Stock.Part {
    private final Stock stock;

    public StockingHatch(IMachineBlockEntity holder) {
        super(holder, GTValues.EV, IO.IN, 0, Stock.SLOTS);
        stock = new Stock(this, "stocking_hatch", true);
        for (CustomFluidTank t : tank.getStorages()) ((View) t).stock = stock;
    }
    @Override protected NotifiableFluidTank createTank(int capacity, int slots, Object... args) {
        return new NotifiableFluidTank(this, IntStream.range(0, slots).<CustomFluidTank>mapToObj(View::new).toList(), IO.IN, IO.NONE);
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
            return got <= 0 ? FluidStack.EMPTY : new FluidStack(shown, got);
        }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) {
            return resource.isFluidEqual(getFluid()) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
        }
        @Override public CompoundTag serializeNBT() { return new CompoundTag(); }
        @Override public void deserializeNBT(CompoundTag tag) {}
    }

    @Override public Stock stock() { return stock; }
    @Override public boolean apart() { return false; }
    @Override public void stocked() { tank.onContentsChanged(); }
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

    // ------------------------------------------------------------------ what a plain hatch does and this one does not
    @Override protected void updateTankSubscription(Direction front) {}
    @Override public boolean swapIO() { return false; }

    @Override public boolean shouldOpenUI(Player player, InteractionHand hand, BlockHitResult hit) { return stock.mayOpen(player); }
    @Override public void attachConfigurators(ConfiguratorPanel panel) {
        super.attachConfigurators(panel);
        panel.attachConfigurators(StockWindow.auto(stock, panel));
    }
    @Override public Widget createUIWidget() { return StockWindow.of(stock); }
}
