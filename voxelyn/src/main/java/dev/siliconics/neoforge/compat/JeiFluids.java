package dev.siliconics.neoforge.compat;

import dev.siliconics.Keys;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import java.util.Optional;
import mezz.jei.api.fabric.constants.FabricTypes;
import mezz.jei.api.fabric.ingredients.fluids.IJeiFluidIngredient;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

/** Fluids as the JEI for Fabric has them, which is the one that runs on Voxelyn. The other JEI classes come from the NeoForge build. */
final class JeiFluids {
    /** Fabric counts 81,000 to a bucket and this mod 1,000. */
    private static final long DROPLETS = 81;

    private JeiFluids() {}

    static Optional<Fluid> of(ITypedIngredient<?> ingredient) { return ingredient.getIngredient(FabricTypes.FLUID_STACK).map(fluid -> fluid.getFluidVariant().getFluid()); }
    /** The fluid a slot shows first, or null if it shows none. */
    static @Nullable ResAmount first(Keys keys, IRecipeSlotView view) {
        IJeiFluidIngredient fluid = view.getIngredients(FabricTypes.FLUID_STACK).findFirst().orElse(null);
        ResKey key = fluid == null ? null : keys.of(fluid.getFluidVariant().getFluid(), fluid.getFluidVariant().getComponentsPatch());
        return key == null ? null : new ResAmount(key, Math.max(1, fluid.getAmount() / DROPLETS));
    }
}
