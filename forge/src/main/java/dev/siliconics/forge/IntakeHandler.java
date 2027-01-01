package dev.siliconics.forge;

import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.core.Maths;
import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Faces;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

/** An {@link Faces.Intake} as a loader handler: one slot or tank that always looks empty and gives nothing out. */
final class IntakeHandler {
    private IntakeHandler() {}

    static IItemHandler items(Faces.Intake intake, RegistryAccess registries) {
        Keys keys = Keys.in(registries);
        return new IItemHandler() {
            @Override public int getSlots() { return 1; }
            @Override public ItemStack getStackInSlot(int slot) { return ItemStack.EMPTY; }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                ResKey key = stack.isEmpty() ? null : keys.of(stack);
                if (key == null) return stack;
                int n = (int) Maths.clamp(intake.insert(key, stack.getCount(), !simulate), 0, stack.getCount());
                return stack.copyWithCount(stack.getCount() - n);
            }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
            @Override public int getSlotLimit(int slot) { return Integer.MAX_VALUE; }
            @Override public boolean isItemValid(int slot, ItemStack stack) { return !stack.isEmpty(); }
        };
    }

    static IFluidHandler fluids(Faces.Intake intake, RegistryAccess registries) {
        Keys keys = Keys.in(registries);
        return new IFluidHandler() {
            private @Nullable ResKey key(FluidStack stack) { return stack.isEmpty() ? null : keys.of(stack.getFluid(), DataComponentPatch.ofTag(stack.getTag())); }
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int tank) { return FluidStack.EMPTY; }
            @Override public int getTankCapacity(int tank) { return Integer.MAX_VALUE; }
            @Override public boolean isFluidValid(int tank, FluidStack stack) { return !stack.isEmpty(); }
            @Override public int fill(FluidStack resource, FluidAction action) {
                ResKey key = key(resource);
                return key == null ? 0 : (int) Maths.clamp(intake.insert(key, resource.getAmount(), action.execute()), 0, resource.getAmount());
            }
            @Override public FluidStack drain(FluidStack resource, FluidAction action) { return FluidStack.EMPTY; }
            @Override public FluidStack drain(int maxDrain, FluidAction action) { return FluidStack.EMPTY; }
        };
    }
}
