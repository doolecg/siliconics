package dev.siliconics.mc;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;

/** A recipe with its name, which newer versions keep apart. */
public record RecipeHolder<T extends Recipe<?>>(ResourceLocation id, T value) {
    public static <T extends Recipe<?>> RecipeHolder<T> of(T recipe) { return new RecipeHolder<>(recipe.getId(), recipe); }
}
