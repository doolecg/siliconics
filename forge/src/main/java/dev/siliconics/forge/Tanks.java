package dev.siliconics.forge;

import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import org.jspecify.annotations.Nullable;

/** A fluid handler told as newer versions do: by tanks, each with what it holds and how much there is room for. */
abstract class Tanks implements IFluidHandler {
    abstract int tanks();
    abstract @Nullable FluidStack in(int tank);
    abstract int room(int tank);

    @Override public final IFluidTankProperties[] getTankProperties() {
        IFluidTankProperties[] out = new IFluidTankProperties[tanks()];
        for (int i = 0; i < out.length; i++) out[i] = new FluidTankProperties(in(i), room(i));
        return out;
    }
}
