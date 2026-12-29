package dev.siliconics.mc;

import com.mojang.serialization.DynamicOps;
import java.util.Optional;

/** What a codec may look things up in. */
public interface HolderLookup {
    interface Provider {
        /** 1.12.2 finds items and blocks without help, so the form itself is enough. */
        default <T> DynamicOps<T> createSerializationContext(DynamicOps<T> ops) { return ops; }
        <T> Optional<Registry<T>> lookup(ResourceKey<? extends Registry<T>> registry);
        default <T> Registry<T> lookupOrThrow(ResourceKey<? extends Registry<T>> registry) { return lookup(registry).orElseThrow(() -> new IllegalStateException("No registry " + registry.location())); }
    }
}
