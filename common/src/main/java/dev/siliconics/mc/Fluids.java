package dev.siliconics.mc;

import net.minecraftforge.fluids.FluidRegistry;

public final class Fluids {
    private Fluids() {}
    public static final Fluid EMPTY = Fluid.NONE, WATER = Fluid.of(FluidRegistry.WATER), LAVA = Fluid.of(FluidRegistry.LAVA);
}
