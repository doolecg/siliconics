package dev.siliconics.neoforge.compat;

import dev.siliconics.Keys;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import java.util.Optional;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/** Fluids as JEI has them on this loader. */
final class JeiFluids {
    private JeiFluids() {}

    static Optional<Fluid> of(ITypedIngredient<?> ingredient) { return ingredient.getIngredient(NeoForgeTypes.FLUID_STACK).map(FluidStack::getFluid); }
    /** The fluid a slot shows first, or null if it shows none. */
    static @Nullable ResAmount first(Keys keys, IRecipeSlotView view) {
        FluidStack fluid = view.getIngredients(NeoForgeTypes.FLUID_STACK).findFirst().orElse(FluidStack.EMPTY);
        ResKey key = fluid.isEmpty() ? null : keys.of(fluid.getFluid(), fluid.getComponentsPatch());
        return key == null ? null : new ResAmount(key, fluid.getAmount());
    }
}
