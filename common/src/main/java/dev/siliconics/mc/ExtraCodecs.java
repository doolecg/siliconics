package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;

public final class ExtraCodecs {
    private ExtraCodecs() {}
    public static final Codec<Integer> NON_NEGATIVE_INT = Codec.intRange(0, Integer.MAX_VALUE), POSITIVE_INT = Codec.intRange(1, Integer.MAX_VALUE);
    public static Codec<Integer> intRange(int from, int to) { return Codec.intRange(from, to); }
    /** Any value at all, kept in the given form. */
    public static <T> Codec<T> converter(DynamicOps<T> ops) { return Codec.PASSTHROUGH.xmap(d -> d.convert(ops).getValue(), v -> new Dynamic<>(ops, v)); }
}
