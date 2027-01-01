package dev.siliconics.forge;

import dev.siliconics.core.Maths;
import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Faces;
import net.minecraft.core.RegistryAccess;
import dev.siliconics.mc.DataComponentPatch;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jspecify.annotations.Nullable;

/** A {@link Faces.Tank} as a loader handler with one tank. */
record TankHandler(Faces.Tank tank, Keys keys) implements IFluidHandler {
    TankHandler(Faces.Tank tank, RegistryAccess registries) { this(tank, Keys.in(registries)); }

    private @Nullable ResKey key(FluidStack stack) { return stack.isEmpty() ? null : keys.of(stack.getFluid(), DataComponentPatch.ofTag(stack.getTag())); }

    private FluidStack stack(@Nullable ResKey key, long amount) {
        Fluid fluid = key == null || amount <= 0 ? null : Keys.fluid(key);
        DataComponentPatch patch = fluid == null ? null : keys.patch(key);
        return patch == null ? FluidStack.EMPTY : new FluidStack(fluid, (int) Math.min(Integer.MAX_VALUE, amount), patch.tag());
    }

    @Override public int getTanks() { return 1; }
    @Override public FluidStack getFluidInTank(int index) { return stack(tank.fluid(), tank.stored()); }
    @Override public int getTankCapacity(int index) { return (int) Math.min(Integer.MAX_VALUE, tank.capacity()); }
    @Override public boolean isFluidValid(int index, FluidStack stack) { return !stack.isEmpty(); }

    @Override public int fill(FluidStack resource, FluidAction action) {
        ResKey key = key(resource);
        return key == null ? 0 : (int) Maths.clamp(tank.insert(key, resource.getAmount(), action.execute()), 0, resource.getAmount());
    }

    @Override public FluidStack drain(FluidStack resource, FluidAction action) {
        ResKey key = key(resource);
        return key == null ? FluidStack.EMPTY : stack(key, Maths.clamp(tank.extract(key, resource.getAmount(), action.execute()), 0, resource.getAmount()));
    }

    @Override public FluidStack drain(int maxDrain, FluidAction action) {
        ResKey key = tank.fluid();
        // A chemical, or a fluid whose mod is gone, has no stack, and what is taken would be lost.
        return key == null || maxDrain <= 0 || stack(key, 1).isEmpty() ? FluidStack.EMPTY : stack(key, Maths.clamp(tank.extract(key, maxDrain, action.execute()), 0, maxDrain));
    }
}
