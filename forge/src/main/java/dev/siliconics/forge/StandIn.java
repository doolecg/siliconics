package dev.siliconics.forge;

import dev.siliconics.platform.Faces;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

/**
 * The handlers a {@link Faces.Proxy} offers. A pipe may keep one for as long as it likes, so each call asks again where the far
 * block is. While that is not loaded or no longer there, the handler holds nothing and takes nothing.
 */
final class StandIn {
    private StandIn() {}

    static @Nullable IItemHandler items(Faces.Proxy proxy, @Nullable EnumFacing side) {
        There<IItemHandler> far = new There<>(Far::items, proxy, side);
        if (far.get() == null) return null;
        return new IItemHandler() {
            private <R> R slot(int index, Function<IItemHandler, R> ask, R otherwise) {
                return far.ask(h -> index >= 0 && index < h.getSlots() ? ask.apply(h) : otherwise, () -> otherwise);
            }
            @Override public int getSlots() { return far.ask(IItemHandler::getSlots, () -> 0); }
            @Override public ItemStack getStackInSlot(int index) { return slot(index, h -> h.getStackInSlot(index), ItemStack.EMPTY); }
            @Override public ItemStack insertItem(int index, ItemStack stack, boolean simulate) { return slot(index, h -> h.insertItem(index, stack, simulate), stack); }
            @Override public ItemStack extractItem(int index, int amount, boolean simulate) { return slot(index, h -> h.extractItem(index, amount, simulate), ItemStack.EMPTY); }
            @Override public int getSlotLimit(int index) { return slot(index, h -> h.getSlotLimit(index), 0); }
            @Override public boolean isItemValid(int index, ItemStack stack) { return slot(index, h -> h.isItemValid(index, stack), false); }
        };
    }

    static @Nullable IFluidHandler fluids(Faces.Proxy proxy, @Nullable EnumFacing side) {
        There<IFluidHandler> far = new There<>(Far::fluids, proxy, side);
        if (far.get() == null) return null;
        return new IFluidHandler() {
            @Override public IFluidTankProperties[] getTankProperties() { return far.ask(IFluidHandler::getTankProperties, () -> new IFluidTankProperties[0]); }
            @Override public int fill(FluidStack resource, boolean commit) { return far.ask(h -> h.fill(resource, commit), () -> 0); }
            @Override public @Nullable FluidStack drain(FluidStack resource, boolean commit) { return far.ask(h -> h.drain(resource, commit), () -> null); }
            @Override public @Nullable FluidStack drain(int most, boolean commit) { return far.ask(h -> h.drain(most, commit), () -> null); }
        };
    }

    static @Nullable IEnergyStorage energy(Faces.Proxy proxy, @Nullable EnumFacing side) {
        There<IEnergyStorage> far = new There<>(Far::energy, proxy, side);
        if (far.get() == null) return null;
        return new IEnergyStorage() {
            @Override public int receiveEnergy(int amount, boolean simulate) { return far.ask(h -> h.receiveEnergy(amount, simulate), () -> 0); }
            @Override public int extractEnergy(int amount, boolean simulate) { return far.ask(h -> h.extractEnergy(amount, simulate), () -> 0); }
            @Override public int getEnergyStored() { return far.ask(IEnergyStorage::getEnergyStored, () -> 0); }
            @Override public int getMaxEnergyStored() { return far.ask(IEnergyStorage::getMaxEnergyStored, () -> 0); }
            @Override public boolean canExtract() { return far.ask(IEnergyStorage::canExtract, () -> false); }
            @Override public boolean canReceive() { return far.ask(IEnergyStorage::canReceive, () -> false); }
        };
    }

    private static final class There<H> {
        private final BiFunction<@Nullable TileEntity, @Nullable EnumFacing, @Nullable H> what;
        private final Faces.Proxy proxy;
        private final @Nullable EnumFacing side;
        private boolean busy;

        There(BiFunction<@Nullable TileEntity, @Nullable EnumFacing, @Nullable H> what, Faces.Proxy proxy, @Nullable EnumFacing side) { this.what = what; this.proxy = proxy; this.side = side; }

        private @Nullable H find() {
            Faces.Target t = proxy.proxyAt(side);
            return t == null || !t.level().isBlockLoaded(t.pos()) ? null : what.apply(t.level().getTileEntity(t.pos()), t.side());
        }
        @Nullable H get() { return ask(h -> h, () -> null); }

        <R> R ask(Function<H, R> question, Supplier<R> otherwise) {
            // The far block may itself read what stands next to it, which could be this link.
            if (busy) return otherwise.get();
            busy = true;
            try {
                H h = find();
                return h == null ? otherwise.get() : question.apply(h);
            } finally {
                busy = false;
            }
        }
    }
}
