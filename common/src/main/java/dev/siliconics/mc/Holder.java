package dev.siliconics.mc;

import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/** A thing together with the registry that knows its groups. */
public record Holder<T>(T value, @Nullable Registry<T> registry) {
    public static <T> Holder<T> direct(T value) { return new Holder<>(value, null); }
    public boolean is(TagKey<T> tag) { return registry != null && registry.in(value, tag); }
    public Stream<TagKey<T>> tags() { return registry == null ? Stream.empty() : registry.tagsOf(value); }
}
