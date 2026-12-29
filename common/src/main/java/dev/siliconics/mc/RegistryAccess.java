package dev.siliconics.mc;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.util.ResourceLocation;
import org.jspecify.annotations.Nullable;

/**
 * The lists that packs can change: parts, matter costs and pad ores. There is one for the whole game, filled before a world opens.
 * {@link #EMPTY} has none of them.
 */
public final class RegistryAccess implements HolderLookup.Provider {
    public static final RegistryAccess EMPTY = new RegistryAccess(), GAME = new RegistryAccess();
    private final Map<ResourceLocation, DataRegistry<?>> lists = new ConcurrentHashMap<>();

    private RegistryAccess() {}

    public static final class DataRegistry<T> extends Registry<T> {
        private final Map<ResourceLocation, T> byId = new LinkedHashMap<>();
        private final Map<T, ResourceLocation> ids = new IdentityHashMap<>();
        private DataRegistry(ResourceLocation name, Map<ResourceLocation, T> entries) { super(name); entries.forEach((id, v) -> { byId.put(id, v); ids.put(v, id); }); }
        @Override public @Nullable ResourceLocation getKey(T value) { return ids.get(value); }
        @Override public Optional<T> getOptional(ResourceLocation id) { return Optional.ofNullable(byId.get(id)); }
        @Override public Set<ResourceLocation> keySet() { return Collections.unmodifiableSet(byId.keySet()); }
    }

    public <T> void fill(ResourceKey<? extends Registry<T>> registry, Map<ResourceLocation, T> entries) { lists.put(registry.location(), new DataRegistry<>(registry.location(), entries)); }

    @SuppressWarnings("unchecked")
    @Override public <T> Optional<Registry<T>> lookup(ResourceKey<? extends Registry<T>> registry) { return Optional.ofNullable((Registry<T>) lists.get(registry.location())); }
    public <T> Registry<T> registryOrThrow(ResourceKey<? extends Registry<T>> registry) { return lookupOrThrow(registry); }
}
