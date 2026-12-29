package dev.siliconics.mc;

import net.minecraft.util.ResourceLocation;

/** The name of a group of things. A group of items named {@code c:ingotcopper} is the ore dictionary's {@code ingotCopper}. */
public record TagKey<T>(ResourceLocation registry, ResourceLocation location) {
    public static <T> TagKey<T> create(ResourceKey<? extends Registry<T>> registry, ResourceLocation id) { return new TagKey<>(registry.location(), id); }
}
