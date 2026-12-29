package dev.siliconics.mc;

import net.minecraft.util.ResourceLocation;

public final class FluidTags {
    private FluidTags() {}
    public static final TagKey<Fluid> WATER = TagKey.create(Registries.FLUID, new ResourceLocation("water")), LAVA = TagKey.create(Registries.FLUID, new ResourceLocation("lava"));
}
