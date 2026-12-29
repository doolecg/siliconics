package dev.siliconics.mc;

import net.minecraft.util.ResourceLocation;

public record RecipeHolder<T extends Recipe<?>>(ResourceLocation id, T value) {}
