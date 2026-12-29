package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.util.ResourceLocation;
import org.jspecify.annotations.Nullable;

/** A view of one kind of thing the game knows: its names and its groups. */
public abstract class Registry<T> {
    public final ResourceLocation name;
    protected Registry(ResourceLocation name) { this.name = name; }

    public abstract @Nullable ResourceLocation getKey(T value);
    public abstract Optional<T> getOptional(ResourceLocation id);
    public abstract Set<ResourceLocation> keySet();
    /** What an unknown name stands for, or null. */
    protected @Nullable T fallback() { return null; }

    public T get(ResourceLocation id) { return getOptional(id).orElseGet(this::fallback); }
    public @Nullable ResourceLocation getDefaultKey() { T none = fallback(); return none == null ? null : getKey(none); }
    public boolean containsKey(ResourceLocation id) { return getOptional(id).isPresent(); }
    public Stream<T> stream() { return keySet().stream().map(this::get); }
    public Holder<T> wrapAsHolder(T value) { return new Holder<>(value, this); }
    public Holder<T> getHolderOrThrow(ResourceKey<T> key) { return wrapAsHolder(getOptional(key.location()).orElseThrow(() -> new IllegalArgumentException("Unknown " + key.location() + " in " + name))); }
    public Registry<T> asLookup() { return this; }

    public Codec<T> byNameCodec() {
        return GameCodecs.ID.comapFlatMap(id -> getOptional(id).map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Unknown " + id + " in " + name)), this::getKey);
    }

    public boolean in(T value, TagKey<T> tag) { return Tags.members(this, tag).contains(value); }
    public Stream<TagKey<T>> tagsOf(T value) { return Tags.names(this).filter(tag -> in(value, tag)); }
    public Optional<HolderSet<T>> getTag(TagKey<T> tag) {
        return Tags.known(this, tag) ? Optional.of(new HolderSet<>(Tags.members(this, tag).stream().map(this::wrapAsHolder).toList())) : Optional.empty();
    }
    public Stream<TagKey<T>> getTagNames() { return Tags.names(this); }
    public Iterable<Holder<T>> getTagOrEmpty(TagKey<T> tag) { return getTag(tag).map(HolderSet::members).orElse(List.of()); }
}
