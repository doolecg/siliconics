package dev.siliconics.core.guide;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/** Finds pages by their titles, their words and the names of their items. */
public final class GuideSearch {
    private GuideSearch() {}

    /**
     * The ids of the pages that hold every word of the query, best first: all words in the title, then in item names, then anywhere.
     * An empty query gives every page in the order given.
     *
     * @param names the display name of an item id
     */
    public static List<String> find(Map<String, GuidePage> pages, String query, Function<String, String> names) {
        List<String> words = new ArrayList<>();
        for (String w : lower(query).split("\\s+")) if (!w.isEmpty()) words.add(w);
        record Hit(String id, int rank) {}
        List<Hit> hits = new ArrayList<>();
        pages.forEach((id, page) -> {
            String title = lower(page.title());
            StringBuilder items = new StringBuilder();
            for (String item : page.allItems()) items.append(lower(names.apply(item))).append('\n');
            String named = title + '\n' + items, all = named + lower(page.plainText());
            if (words.stream().allMatch(all::contains)) {
                hits.add(new Hit(id, words.stream().allMatch(title::contains) ? 0 : words.stream().allMatch(named::contains) ? 1 : 2));
            }
        });
        return hits.stream().sorted(Comparator.comparingInt(Hit::rank)).map(Hit::id).toList();
    }

    private static String lower(String s) { return s.toLowerCase(Locale.ROOT); }
}
