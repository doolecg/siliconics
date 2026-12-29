package dev.siliconics.forge;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.DataComponentPatch;
import net.minecraftforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/** Fluids as Forge hands them round and as the mod names them. An empty stack is null here. */
public final class FluidStacks {
    private FluidStacks() {}

    public static @Nullable ResKey key(Keys keys, @Nullable FluidStack stack) {
        return stack == null || stack.amount <= 0 ? null : keys.of(dev.siliconics.mc.Fluid.of(stack.getFluid()), patch(stack));
    }
    static DataComponentPatch patch(FluidStack stack) { return stack.tag == null || stack.tag.isEmpty() ? DataComponentPatch.EMPTY : new DataComponentPatch(0, stack.tag.copy(), null); }
    static @Nullable FluidStack of(dev.siliconics.mc.@Nullable Fluid fluid, @Nullable DataComponentPatch patch, long amount) {
        if (fluid == null || patch == null || fluid.forge() == null || amount <= 0) return null;
        return new FluidStack(fluid.forge(), (int) Math.min(Integer.MAX_VALUE, amount), patch.tag() == null ? null : patch.tag().copy());
    }
    /** What a key stands for, or null for a chemical, or a fluid whose mod is gone. */
    public static @Nullable FluidStack of(Keys keys, @Nullable ResKey key, long amount) { return key == null ? null : of(Keys.fluid(key), keys.patch(key), amount); }
    static int amount(@Nullable FluidStack stack) { return stack == null ? 0 : stack.amount; }
}
