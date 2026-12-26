package dev.siliconics;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Every setting, declared here by the feature that uses it. The loader builds its config files from {@link #all()} and then
 * binds each option to the loaded value. Until then an option gives its default.
 */
public final class Config {
    public enum Side { SERVER, CLIENT }

    public static final class Option<T> {
        public final Side side;
        /** Dotted path, such as {@code power.copperWatts}. The part before the last dot is the section. */
        public final String path;
        public final T standard;
        /** Limits for numbers, null for everything else. */
        public final T min, max;
        public final String comment;
        private volatile Supplier<? extends T> value;
        private volatile Consumer<T> keep = changed -> value = () -> changed;

        private Option(Side side, String path, T standard, T min, T max, String comment) {
            this.side = side; this.path = path; this.standard = standard; this.min = min; this.max = max; this.comment = comment;
            this.value = () -> standard;
        }

        public T get() { return value.get(); }
        public void bind(Supplier<? extends T> loaded) { value = loaded; }
        /** For choices a player makes in a screen. The loader writes it to the config file. */
        public void set(T changed) { keep.accept(changed); }
        public void keeper(Consumer<T> write) { keep = write; }
    }

    private static final List<Option<?>> ALL = new ArrayList<>();

    private Config() {}

    public static List<Option<?>> all() { return ALL; }

    private static <T> Option<T> add(Option<T> o) { ALL.add(o); return o; }

    public static Option<Integer> number(String path, int standard, int min, int max, String comment) { return add(new Option<>(Side.SERVER, path, standard, min, max, comment)); }
    public static Option<Long> number(String path, long standard, long min, long max, String comment) { return add(new Option<>(Side.SERVER, path, standard, min, max, comment)); }
    public static Option<Double> number(String path, double standard, double min, double max, String comment) { return add(new Option<>(Side.SERVER, path, standard, min, max, comment)); }
    public static Option<Boolean> flag(String path, boolean standard, String comment) { return add(new Option<>(Side.SERVER, path, standard, null, null, comment)); }
    public static <E extends Enum<E>> Option<E> choice(String path, E standard, String comment) { return add(new Option<>(Side.SERVER, path, standard, null, null, comment)); }
    public static Option<List<String>> names(String path, List<String> standard, String comment) { return add(new Option<>(Side.SERVER, path, standard, null, null, comment)); }

    public static Option<Double> clientNumber(String path, double standard, double min, double max, String comment) { return add(new Option<>(Side.CLIENT, path, standard, min, max, comment)); }
    public static Option<Integer> clientCount(String path, int standard, int min, int max, String comment) { return add(new Option<>(Side.CLIENT, path, standard, min, max, comment)); }
    public static Option<Boolean> clientFlag(String path, boolean standard, String comment) { return add(new Option<>(Side.CLIENT, path, standard, null, null, comment)); }
}
