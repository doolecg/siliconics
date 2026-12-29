package dev.siliconics.forge;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.Stacks;
import dev.siliconics.platform.Faces;
import net.minecraft.item.ItemStack;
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
                int n = (int) Math.clamp(intake.insert(key, stack.getCount(), !simulate), 0, stack.getCount());
                return Stacks.copyWithCount(stack, stack.getCount() - n);
            }
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
            @Override public int getSlotLimit(int slot) { return Integer.MAX_VALUE; }
            @Override public boolean isItemValid(int slot, ItemStack stack) { return !stack.isEmpty(); }
        };
    }

    static IFluidHandler fluids(Faces.Intake intake, RegistryAccess registries) {
        Keys keys = Keys.in(registries);
        return new Tanks() {
            @Override int tanks() { return 1; }
            @Override @Nullable FluidStack in(int tank) { return null; }
            @Override int room(int tank) { return Integer.MAX_VALUE; }
            @Override public int fill(@Nullable FluidStack resource, boolean commit) {
                ResKey key = FluidStacks.key(keys, resource);
                return key == null ? 0 : (int) Math.clamp(intake.insert(key, resource.amount, commit), 0, resource.amount);
            }
            @Override public @Nullable FluidStack drain(FluidStack resource, boolean commit) { return null; }
            @Override public @Nullable FluidStack drain(int most, boolean commit) { return null; }
        };
    }
}
