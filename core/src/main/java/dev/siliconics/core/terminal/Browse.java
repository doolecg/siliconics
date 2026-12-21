package dev.siliconics.core.terminal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/** Search, sort and view of a terminal grid. */
public final class Browse {
    /** What the grid knows about one entry. */
    public interface Item {
        String name();
        String mod();
        List<String> tags();
        String tooltip();
        long count();
        boolean craftable();
    }

    public enum Order { NAME, COUNT, MOD }
    public enum View { ALL, STORED, CRAFTABLE }

    private Browse() {}

    /**
     * Words separated by spaces must all match, and {@code |} separates alternatives. A word matches the name, or with
     * {@code @} the mod, with {@code #} a tag and with {@code $} the tooltip.
     */
    public static <T extends Item> Predicate<T> search(String query) {
        List<Predicate<T>> any = new ArrayList<>();
        for (String group : query.toLowerCase(Locale.ROOT).split("\\|")) {
            Predicate<T> all = null;
            for (String word : group.trim().split("\\s+")) {
                Predicate<T> one = word(word);
                if (one != null) all = all == null ? one : all.and(one);
            }
            if (all != null) any.add(all);
        }
        return any.isEmpty() ? item -> true : item -> any.stream().anyMatch(p -> p.test(item));
    }

    private static <T extends Item> Predicate<T> word(String word) {
        if (word.isEmpty()) return null;
        char first = word.charAt(0);
        boolean marked = first == '@' || first == '#' || first == '$';
        String text = marked ? word.substring(1) : word;
        if (text.isEmpty()) return null;
        return switch (marked ? first : ' ') {
            case '@' -> item -> has(item.mod(), text);
            case '#' -> item -> item.tags().stream().anyMatch(tag -> has(tag, text));
            case '$' -> item -> has(item.tooltip(), text);
            default -> item -> has(item.name(), text);
        };
    }

    private static boolean has(String in, String part) { return in.toLowerCase(Locale.ROOT).contains(part); }

    /** The entries to show, in order. */
    public static <T extends Item> List<T> arrange(Collection<T> all, View view, Order order, boolean descending, Predicate<? super T> search) {
        Comparator<T> by = Comparator.comparing((T item) -> item.name().toLowerCase(Locale.ROOT));
        if (order == Order.COUNT) by = Comparator.<T>comparingLong(Item::count).thenComparing(by);
        if (order == Order.MOD) by = Comparator.comparing((T item) -> item.mod()).thenComparing(by);
        List<T> out = new ArrayList<>();
        for (T item : all) {
            boolean seen = switch (view) {
                case ALL -> true;
                case STORED -> item.count() > 0;
                case CRAFTABLE -> item.craftable();
            };
            if (seen && search.test(item)) out.add(item);
        }
        out.sort(descending ? by.reversed() : by);
        return out;
    }
}
