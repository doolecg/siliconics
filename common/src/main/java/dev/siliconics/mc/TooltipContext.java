package dev.siliconics.mc;

import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

public record TooltipContext(HolderLookup.@Nullable Provider registries, @Nullable World level) {}
