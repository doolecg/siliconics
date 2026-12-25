package dev.siliconics.neoforge;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Faces;
import java.util.List;
import java.util.function.LongSupplier;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

/**
 * A {@link Faces.Access} as a loader handler: one slot for each thing on offer and an empty one at the end to put into.
 * A move that is not simulated happens at once, since 1.21.1 has no transactions to wait for.
 */
final class AccessHandler {
    private final Faces.Access access;
    private final Keys keys;
    private final LongSupplier clock;
    /** A fluid card offers chemicals too, which are not for a pipe of fluids. */
    private final ResKey.Kind kind;
    private List<ResKey> slots = List.of();
    private long listed = Long.MIN_VALUE;

    private AccessHandler(Faces.Access access, RegistryAccess registries, LongSupplier clock, ResKey.Kind kind) {
        this.kind = kind;
        this.access = access;
        keys = Keys.in(registries);
        this.clock = clock;
    }

    /** The list only changes between ticks, so that a pipe that asks and then takes finds each thing where it saw it. */
    private List<ResKey> slots() {
        long now = clock.getAsLong();
        if (now != listed) {
            listed = now;
            slots = access.offered().stream().filter(key -> key.kind() == kind).toList();
        }
        return slots;
    }
    private @Nullable ResKey at(int index) {
        List<ResKey> now = slots();
        return index >= 0 && index < now.size() ? now.get(index) : null;
    }

    private long move(ResKey key, long amount, boolean in, boolean simulate) {
        long n = Math.min(amount, access.can(key, amount, in));
        if (n <= 0) return 0;
        if (!simulate) {
            access.hold(key, n, in);
            access.move(key, n, in);
        }
        return n;
    }

    static IItemHandler items(Faces.Access access, RegistryAccess registries, LongSupplier clock) {
        AccessHandler a = new AccessHandler(access, registries, clock, ResKey.Kind.ITEM);
        return new IItemHandler() {
            @Override public int getSlots() { return a.slots().size() + 1; }
            /** No more than a stack is shown, since other mods take what a slot shows to fit in one. */
            @Override public ItemStack getStackInSlot(int slot) {
                ResKey key = a.at(slot);
                if (key == null) return ItemStack.EMPTY;
                ItemStack like = a.keys.stack(key, 1);
                return like.isEmpty() ? like : like.copyWithCount((int) Math.min(like.getMaxStackSize(), access.stored(key)));
            }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                ResKey key = stack.isEmpty() ? null : a.keys.of(stack);
                if (key == null) return stack;
                return stack.copyWithCount(stack.getCount() - (int) a.move(key, stack.getCount(), true, simulate));
            }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                ResKey key = a.at(slot);
                if (key == null || amount <= 0) return ItemStack.EMPTY;
                ItemStack like = a.keys.stack(key, 1);
                if (like.isEmpty()) return ItemStack.EMPTY;
                return like.copyWithCount((int) a.move(key, Math.min(amount, like.getMaxStackSize()), false, simulate));
            }
            @Override public int getSlotLimit(int slot) { return Integer.MAX_VALUE; }
            @Override public boolean isItemValid(int slot, ItemStack stack) { return !stack.isEmpty(); }
        };
    }

    static IFluidHandler fluids(Faces.Access access, RegistryAccess registries, LongSupplier clock) {
        AccessHandler a = new AccessHandler(access, registries, clock, ResKey.Kind.FLUID);
        return new IFluidHandler() {
            private @Nullable ResKey key(FluidStack stack) { return stack.isEmpty() ? null : a.keys.of(stack.getFluid(), stack.getComponentsPatch()); }
            private FluidStack stack(@Nullable ResKey key, long amount) {
                Fluid fluid = key == null || amount <= 0 ? null : Keys.fluid(key);
                DataComponentPatch patch = fluid == null ? null : a.keys.patch(key);
                return patch == null ? FluidStack.EMPTY : new FluidStack(fluid.builtInRegistryHolder(), (int) Math.min(Integer.MAX_VALUE, amount), patch);
            }
            @Override public int getTanks() { return a.slots().size() + 1; }
            @Override public FluidStack getFluidInTank(int tank) {
                ResKey key = a.at(tank);
                return key == null ? FluidStack.EMPTY : stack(key, access.stored(key));
            }
            @Override public int getTankCapacity(int tank) { return Integer.MAX_VALUE; }
            @Override public boolean isFluidValid(int tank, FluidStack stack) { return !stack.isEmpty(); }
            @Override public int fill(FluidStack resource, FluidAction action) {
                ResKey key = key(resource);
                return key == null ? 0 : (int) a.move(key, resource.getAmount(), true, action.simulate());
            }
            @Override public FluidStack drain(FluidStack resource, FluidAction action) {
                ResKey key = key(resource);
                return key == null ? FluidStack.EMPTY : stack(key, a.move(key, resource.getAmount(), false, action.simulate()));
            }
            @Override public FluidStack drain(int maxDrain, FluidAction action) {
                ResKey key = a.at(0);
                return key == null || maxDrain <= 0 ? FluidStack.EMPTY : stack(key, a.move(key, maxDrain, false, action.simulate()));
            }
        };
    }
}
