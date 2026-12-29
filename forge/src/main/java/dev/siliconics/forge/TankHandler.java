package dev.siliconics.forge;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.platform.Faces;
import net.minecraftforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/** A {@link Faces.Tank} as a loader handler with one tank. */
final class TankHandler extends Tanks {
    private final Faces.Tank tank;
    private final Keys keys;
    TankHandler(Faces.Tank tank, RegistryAccess registries) { this.tank = tank; keys = Keys.in(registries); }

    @Override int tanks() { return 1; }
    @Override @Nullable FluidStack in(int index) { return FluidStacks.of(keys, tank.fluid(), tank.stored()); }
    @Override int room(int index) { return (int) Math.min(Integer.MAX_VALUE, tank.capacity()); }

    @Override public int fill(@Nullable FluidStack resource, boolean commit) {
        ResKey key = FluidStacks.key(keys, resource);
        return key == null ? 0 : (int) Math.clamp(tank.insert(key, resource.amount, commit), 0, resource.amount);
    }
    @Override public @Nullable FluidStack drain(@Nullable FluidStack resource, boolean commit) {
        ResKey key = FluidStacks.key(keys, resource);
        return key == null ? null : FluidStacks.of(keys, key, Math.clamp(tank.extract(key, resource.amount, commit), 0, resource.amount));
    }
    @Override public @Nullable FluidStack drain(int most, boolean commit) {
        ResKey key = tank.fluid();
        // A chemical, or a fluid whose mod is gone, has no stack, and what is taken would be lost.
        return key == null || most <= 0 || FluidStacks.of(keys, key, 1) == null ? null : FluidStacks.of(keys, key, Math.clamp(tank.extract(key, most, commit), 0, most));
    }
}
