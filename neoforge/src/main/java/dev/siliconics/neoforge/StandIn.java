package dev.siliconics.neoforge;

import dev.siliconics.platform.Faces;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

/**
 * The handlers a {@link Faces.Proxy} offers. A pipe may keep one for as long as it likes, so each call asks again where the far
 * block is. While that is not loaded or no longer there, the handler holds nothing and takes nothing.
 */
final class StandIn {
    private StandIn() {}

    /** A handler that stands in for another. */
    private interface Lead { Far<?> far(); }

    /** The far handler itself, or what was given if it is the block's own. Plates look through a link, as the block behind it may be one that they know. */
    @SuppressWarnings("unchecked")
    static <H> @Nullable H through(@Nullable H handler) { return handler instanceof Lead l ? (H) l.far().get() : handler; }

    static @Nullable IItemHandler items(BlockCapability<IItemHandler, @Nullable Direction> what, Faces.Proxy proxy, @Nullable Direction side) {
        Far<IItemHandler> far = new Far<>(what, proxy, side);
        if (far.get() == null) return null;
        class Slots implements IItemHandler, Lead {
            @Override public Far<?> far() { return far; }
            private <R> R slot(int index, Function<IItemHandler, R> ask, R otherwise) {
                return far.ask(h -> index >= 0 && index < h.getSlots() ? ask.apply(h) : otherwise, () -> otherwise);
            }
            @Override public int getSlots() { return far.ask(IItemHandler::getSlots, () -> 0); }
            @Override public ItemStack getStackInSlot(int index) { return slot(index, h -> h.getStackInSlot(index), ItemStack.EMPTY); }
            @Override public ItemStack insertItem(int index, ItemStack stack, boolean simulate) { return slot(index, h -> h.insertItem(index, stack, simulate), stack); }
            @Override public ItemStack extractItem(int index, int amount, boolean simulate) { return slot(index, h -> h.extractItem(index, amount, simulate), ItemStack.EMPTY); }
            @Override public int getSlotLimit(int index) { return slot(index, h -> h.getSlotLimit(index), 0); }
            @Override public boolean isItemValid(int index, ItemStack stack) { return slot(index, h -> h.isItemValid(index, stack), false); }
        }
        return new Slots();
    }

    static @Nullable IFluidHandler fluids(BlockCapability<IFluidHandler, @Nullable Direction> what, Faces.Proxy proxy, @Nullable Direction side) {
        Far<IFluidHandler> far = new Far<>(what, proxy, side);
        if (far.get() == null) return null;
        class Tanks implements IFluidHandler, Lead {
            @Override public Far<?> far() { return far; }
            private <R> R tank(int index, Function<IFluidHandler, R> ask, R otherwise) {
                return far.ask(h -> index >= 0 && index < h.getTanks() ? ask.apply(h) : otherwise, () -> otherwise);
            }
            @Override public int getTanks() { return far.ask(IFluidHandler::getTanks, () -> 0); }
            @Override public FluidStack getFluidInTank(int index) { return tank(index, h -> h.getFluidInTank(index), FluidStack.EMPTY); }
            @Override public int getTankCapacity(int index) { return tank(index, h -> h.getTankCapacity(index), 0); }
            @Override public boolean isFluidValid(int index, FluidStack stack) { return tank(index, h -> h.isFluidValid(index, stack), false); }
            @Override public int fill(FluidStack resource, FluidAction action) { return far.ask(h -> h.fill(resource, action), () -> 0); }
            @Override public FluidStack drain(FluidStack resource, FluidAction action) { return far.ask(h -> h.drain(resource, action), () -> FluidStack.EMPTY); }
            @Override public FluidStack drain(int maxDrain, FluidAction action) { return far.ask(h -> h.drain(maxDrain, action), () -> FluidStack.EMPTY); }
        }
        return new Tanks();
    }

    static @Nullable IEnergyStorage energy(BlockCapability<IEnergyStorage, @Nullable Direction> what, Faces.Proxy proxy, @Nullable Direction side) {
        Far<IEnergyStorage> far = new Far<>(what, proxy, side);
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

    /** The far handler, looked up again only when the far block changes. */
    private static final class Far<H> {
        private final BlockCapability<H, @Nullable Direction> what;
        private final Faces.Proxy proxy;
        private final @Nullable Direction side;
        private @Nullable BlockCapabilityCache<H, @Nullable Direction> cache;
        private boolean busy;

        Far(BlockCapability<H, @Nullable Direction> what, Faces.Proxy proxy, @Nullable Direction side) { this.what = what; this.proxy = proxy; this.side = side; }

        @Nullable H get() {
            Faces.Target t = proxy.proxyAt(side);
            if (t == null) return null;
            if (cache == null || cache.level() != t.level() || !cache.pos().equals(t.pos())) cache = BlockCapabilityCache.create(what, t.level(), t.pos(), t.side());
            return cache.getCapability();
        }

        <R> R ask(Function<H, R> question, Supplier<R> otherwise) {
            // The far block may itself read what stands next to it, which could be this link.
            if (busy) return otherwise.get();
            busy = true;
            try {
                H h = get();
                return h == null ? otherwise.get() : question.apply(h);
            } finally {
                busy = false;
            }
        }
    }
}
