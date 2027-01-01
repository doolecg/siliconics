package dev.siliconics.mc;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** The registries to read and write saved values with, which this version does not hand to the methods that save. */
public final class Lookups {
    private Lookups() {}
    private static final RegistryAccess BUILT_IN = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

    /** A block entity that is read with its chunk has no level yet; what it keeps names only the game's own registries. */
    public static RegistryAccess of(@Nullable Level level) { return level == null ? BUILT_IN : level.registryAccess(); }
}
