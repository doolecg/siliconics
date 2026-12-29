package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import net.minecraft.util.ResourceLocation;

/** The name of one entry in one registry. */
public record ResourceKey<T>(ResourceLocation registry, ResourceLocation location) {
    private static final ResourceLocation ROOT = new ResourceLocation("root");

    public static <T> ResourceKey<T> create(ResourceKey<? extends Registry<T>> registry, ResourceLocation id) { return new ResourceKey<>(registry.location, id); }
    public static <T> ResourceKey<Registry<T>> createRegistryKey(ResourceLocation id) { return new ResourceKey<>(ROOT, id); }
    public static <T> Codec<ResourceKey<T>> codec(ResourceKey<? extends Registry<T>> registry) { return GameCodecs.ID.xmap(id -> create(registry, id), ResourceKey::location); }
}
