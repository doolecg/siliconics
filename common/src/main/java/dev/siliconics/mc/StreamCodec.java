package dev.siliconics.mc;

import com.mojang.datafixers.util.Function3;
import com.mojang.datafixers.util.Function4;
import com.mojang.datafixers.util.Function5;
import com.mojang.datafixers.util.Function6;
import com.mojang.datafixers.util.Function7;
import java.util.function.BiFunction;
import java.util.function.Function;

/** Reads and writes one kind of value in a packet. */
public interface StreamCodec<B, V> extends StreamDecoder<B, V>, StreamEncoder<B, V> {
    static <B, V> StreamCodec<B, V> of(StreamEncoder<B, V> write, StreamDecoder<B, V> read) {
        return new StreamCodec<>() {
            @Override public V decode(B buf) { return read.decode(buf); }
            @Override public void encode(B buf, V value) { write.encode(buf, value); }
        };
    }
    @FunctionalInterface
    interface CodecOperation<B, S, T> { StreamCodec<B, T> apply(StreamCodec<B, S> codec); }

    default <O> StreamCodec<B, O> apply(CodecOperation<B, V, O> operation) { return operation.apply(this); }
    default <O> StreamCodec<B, O> map(Function<? super V, ? extends O> to, Function<? super O, ? extends V> from) { return of((buf, v) -> encode(buf, from.apply(v)), buf -> to.apply(decode(buf))); }
    @SuppressWarnings("unchecked")
    default <S extends B> StreamCodec<S, V> cast() { return (StreamCodec<S, V>) this; }

    static <B, C, T1, T2> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2, Function<C, T2> g2, BiFunction<T1, T2, C> make) {
        return of((buf, v) -> { c1.encode(buf, g1.apply(v)); c2.encode(buf, g2.apply(v)); }, buf -> make.apply(c1.decode(buf), c2.decode(buf)));
    }
    static <B, C, T1, T2, T3> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2, Function<C, T2> g2, StreamCodec<? super B, T3> c3, Function<C, T3> g3,
            Function3<T1, T2, T3, C> make) {
        return of((buf, v) -> { c1.encode(buf, g1.apply(v)); c2.encode(buf, g2.apply(v)); c3.encode(buf, g3.apply(v)); }, buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf)));
    }
    static <B, C, T1, T2, T3, T4> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2, Function<C, T2> g2, StreamCodec<? super B, T3> c3, Function<C, T3> g3,
            StreamCodec<? super B, T4> c4, Function<C, T4> g4, Function4<T1, T2, T3, T4, C> make) {
        return of((buf, v) -> { c1.encode(buf, g1.apply(v)); c2.encode(buf, g2.apply(v)); c3.encode(buf, g3.apply(v)); c4.encode(buf, g4.apply(v)); },
                buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf), c4.decode(buf)));
    }
    static <B, C, T1, T2, T3, T4, T5> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2, Function<C, T2> g2, StreamCodec<? super B, T3> c3, Function<C, T3> g3,
            StreamCodec<? super B, T4> c4, Function<C, T4> g4, StreamCodec<? super B, T5> c5, Function<C, T5> g5, Function5<T1, T2, T3, T4, T5, C> make) {
        return of((buf, v) -> { c1.encode(buf, g1.apply(v)); c2.encode(buf, g2.apply(v)); c3.encode(buf, g3.apply(v)); c4.encode(buf, g4.apply(v)); c5.encode(buf, g5.apply(v)); },
                buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf), c4.decode(buf), c5.decode(buf)));
    }
    static <B, C, T1, T2, T3, T4, T5, T6> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2, Function<C, T2> g2, StreamCodec<? super B, T3> c3, Function<C, T3> g3,
            StreamCodec<? super B, T4> c4, Function<C, T4> g4, StreamCodec<? super B, T5> c5, Function<C, T5> g5, StreamCodec<? super B, T6> c6, Function<C, T6> g6, Function6<T1, T2, T3, T4, T5, T6, C> make) {
        return of((buf, v) -> { c1.encode(buf, g1.apply(v)); c2.encode(buf, g2.apply(v)); c3.encode(buf, g3.apply(v)); c4.encode(buf, g4.apply(v)); c5.encode(buf, g5.apply(v)); c6.encode(buf, g6.apply(v)); },
                buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf), c4.decode(buf), c5.decode(buf), c6.decode(buf)));
    }
    static <B, C, T1, T2, T3, T4, T5, T6, T7> StreamCodec<B, C> composite(StreamCodec<? super B, T1> c1, Function<C, T1> g1, StreamCodec<? super B, T2> c2, Function<C, T2> g2, StreamCodec<? super B, T3> c3, Function<C, T3> g3, StreamCodec<? super B, T4> c4, Function<C, T4> g4, StreamCodec<? super B, T5> c5, Function<C, T5> g5, StreamCodec<? super B, T6> c6, Function<C, T6> g6, StreamCodec<? super B, T7> c7, Function<C, T7> g7,
            Function7<T1, T2, T3, T4, T5, T6, T7, C> make) {
        return of((buf, v) -> { c1.encode(buf, g1.apply(v)); c2.encode(buf, g2.apply(v)); c3.encode(buf, g3.apply(v)); c4.encode(buf, g4.apply(v)); c5.encode(buf, g5.apply(v)); c6.encode(buf, g6.apply(v)); c7.encode(buf, g7.apply(v)); },
                buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf), c4.decode(buf), c5.decode(buf), c6.decode(buf), c7.decode(buf)));
    }
}
