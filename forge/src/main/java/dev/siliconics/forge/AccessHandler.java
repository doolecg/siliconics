package dev.siliconics.forge;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;
import net.minecraft.core.RegistryAccess;
import dev.siliconics.mc.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

/**
 * A {@link Faces.Access} as a loader handler: one slot for each thing on offer and an empty one at the end to put into.
 * A move that is not simulated happens at once, since 1.20.1 has no transactions to wait for.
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
    /** A new kind gets its slot at once, at the end, for whoever has to take it out again in the same tick. */
    private void list(ResKey key) {
        if (slots().contains(key)) return;
        slots = new ArrayList<>(slots);
        slots.add(key);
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

    /** Made for something that has a port for our own plates. */
    private interface Ported { Faces.Access access(); }
    static @Nullable ResourcePort port(Object handler) { return handler instanceof Ported p ? p.access().port() : null; }

    static IItemHandler items(Faces.Access access, RegistryAccess registries, LongSupplier clock) {
        AccessHandler a = new AccessHandler(access, registries, clock, ResKey.Kind.ITEM);
        class Slots implements IItemHandler, Ported {
            @Override public Faces.Access access() { return access; }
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
                int in = (int) a.move(key, stack.getCount(), true, simulate);
                if (!simulate && in > 0) a.list(key);
                return stack.copyWithCount(stack.getCount() - in);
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
        }
        return new Slots();
    }

    /** Create takes an amount of a thousand million for one that never ends. */
    private static final long MOST = 999_999_999;
    /** The slots of a package. Each of its stacks needs an empty slot to go to. */
    private static final int PACKAGE = 9;
    /** The most a Packager takes out of a slot at once. */
    private static final int STACK = 64;

    /**
     * The same for a Packager of Create. It counts what the slots hold as the stock, so each shows all there is of its kind, and
     * it empties or fills a package in one tick. It takes what a simulated call said as done and never looks at what the real
     * one gave, so each answer here has to hold.
     *
     * @param access made by {@link Faces.Access#whole}
     */
    static IItemHandler packages(Faces.Access access, RegistryAccess registries, LongSupplier clock) {
        AccessHandler a = new AccessHandler(access, registries, clock, ResKey.Kind.ITEM);
        return new IItemHandler() {
            /** What can be taken of each kind while the storage is in this state. A Packager asks every slot again for each stack it packs. */
            private final Map<ResKey, Long> sure = new HashMap<>();
            private @Nullable Object state;
            private long at = Long.MIN_VALUE;

            private long sure(int slot, ResKey key) {
                long tick = clock.getAsLong();
                // A Packager goes through the slots from the first on, with nothing else running in between, and looking is dear.
                if (slot == 0 || at != tick) {
                    Object now = access.state();
                    if (at != tick || now == null || !now.equals(state)) sure.clear();
                    at = tick;
                    state = now;
                }
                return sure.computeIfAbsent(key, k -> access.can(k, MOST, false));
            }

            @Override public int getSlots() { return a.slots().size() + PACKAGE; }
            @Override public ItemStack getStackInSlot(int slot) {
                ResKey key = a.at(slot);
                if (key == null) return ItemStack.EMPTY;
                ItemStack like = a.keys.stack(key, 1);
                return like.isEmpty() ? like : like.copyWithCount((int) Math.min(MOST, access.stored(key)));
            }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                int free = slot - a.slots().size();
                ResKey key = stack.isEmpty() || free < 0 ? null : a.keys.of(stack);
                if (key == null) return stack;
                long n = stack.getCount();
                if (simulate) {
                    // The stacks in the slots before this one need room as well.
                    long all = n + (long) free * stack.getMaxStackSize();
                    return access.can(key, all, true) >= all ? ItemStack.EMPTY : stack;
                }
                // Promised just before. What has no room after all stays in the plate until it has.
                access.hold(key, n, true);
                access.move(key, n, true);
                return ItemStack.EMPTY;
            }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                // Create 6.0.8 counts the stock by asking for all a slot could hold. What it packs it asks for by the stack.
                if (simulate && amount > STACK) return getStackInSlot(slot);
                ResKey key = a.at(slot);
                ItemStack like = key == null || amount <= 0 ? ItemStack.EMPTY : a.keys.stack(key, 1);
                if (like.isEmpty()) return ItemStack.EMPTY;
                long n = Math.min(sure(slot, key), Math.min(amount, like.getMaxStackSize()));
                if (n <= 0) return ItemStack.EMPTY;
                if (!simulate) {
                    access.hold(key, n, false);
                    access.move(key, n, false);
                    // Nothing but this changed, so what is known of the other kinds still holds.
                    // A store may give more when it is asked again, so a kind that is used up is forgotten.
                    sure.computeIfPresent(key, (k, had) -> had > n ? had - n : null);
                    state = access.state();
                }
                return like.copyWithCount((int) n);
            }
            /** An empty slot takes one stack. Create 6.0.8 would otherwise try all of a package in the first one. */
            @Override public int getSlotLimit(int slot) { return a.at(slot) == null ? STACK : Integer.MAX_VALUE; }
            @Override public boolean isItemValid(int slot, ItemStack stack) { return !stack.isEmpty(); }
        };
    }

    static IFluidHandler fluids(Faces.Access access, RegistryAccess registries, LongSupplier clock) {
        AccessHandler a = new AccessHandler(access, registries, clock, ResKey.Kind.FLUID);
        class Tanks implements IFluidHandler, Ported {
            @Override public Faces.Access access() { return access; }
            private @Nullable ResKey key(FluidStack stack) { return stack.isEmpty() ? null : a.keys.of(stack.getFluid(), DataComponentPatch.ofTag(stack.getTag())); }
            private FluidStack stack(@Nullable ResKey key, long amount) {
                Fluid fluid = key == null || amount <= 0 ? null : Keys.fluid(key);
                DataComponentPatch patch = fluid == null ? null : a.keys.patch(key);
                return patch == null ? FluidStack.EMPTY : new FluidStack(fluid, (int) Math.min(Integer.MAX_VALUE, amount), patch.tag());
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
        }
        return new Tanks();
    }
}
