package dev.siliconics.forge;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.Stacks;
import dev.siliconics.platform.Faces;
import java.util.List;
import java.util.function.LongSupplier;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

/**
 * A {@link Faces.Access} as a loader handler: one slot for each thing on offer and an empty one at the end to put into.
 * A move that is not simulated happens at once, since 1.12.2 has no transactions to wait for.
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
                return like.isEmpty() ? like : Stacks.copyWithCount(like, (int) Math.min(like.getMaxStackSize(), access.stored(key)));
            }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                ResKey key = stack.isEmpty() ? null : a.keys.of(stack);
                if (key == null) return stack;
                return Stacks.copyWithCount(stack, stack.getCount() - (int) a.move(key, stack.getCount(), true, simulate));
            }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                ResKey key = a.at(slot);
                if (key == null || amount <= 0) return ItemStack.EMPTY;
                ItemStack like = a.keys.stack(key, 1);
                if (like.isEmpty()) return ItemStack.EMPTY;
                return Stacks.copyWithCount(like, (int) a.move(key, Math.min(amount, like.getMaxStackSize()), false, simulate));
            }
            @Override public int getSlotLimit(int slot) { return Integer.MAX_VALUE; }
            @Override public boolean isItemValid(int slot, ItemStack stack) { return !stack.isEmpty(); }
        };
    }

    static IFluidHandler fluids(Faces.Access access, RegistryAccess registries, LongSupplier clock) {
        AccessHandler a = new AccessHandler(access, registries, clock, ResKey.Kind.FLUID);
        return new Tanks() {
            @Override int tanks() { return a.slots().size() + 1; }
            @Override @Nullable FluidStack in(int tank) {
                ResKey key = a.at(tank);
                return key == null ? null : FluidStacks.of(a.keys, key, access.stored(key));
            }
            @Override int room(int tank) { return Integer.MAX_VALUE; }
            @Override public int fill(@Nullable FluidStack resource, boolean commit) {
                ResKey key = FluidStacks.key(a.keys, resource);
                return key == null ? 0 : (int) a.move(key, resource.amount, true, !commit);
            }
            @Override public @Nullable FluidStack drain(@Nullable FluidStack resource, boolean commit) {
                ResKey key = FluidStacks.key(a.keys, resource);
                return key == null || Keys.fluid(key) == null ? null : FluidStacks.of(a.keys, key, a.move(key, resource.amount, false, !commit));
            }
            @Override public @Nullable FluidStack drain(int most, boolean commit) {
                ResKey key = a.at(0);
                // A fluid whose mod is gone has no stack, and what is taken would be lost.
                return key == null || most <= 0 || FluidStacks.of(a.keys, key, 1) == null ? null : FluidStacks.of(a.keys, key, a.move(key, most, false, !commit));
            }
        };
    }
}
