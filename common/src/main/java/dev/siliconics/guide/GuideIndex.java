package dev.siliconics.guide;

import dev.siliconics.Siliconics;
import dev.siliconics.core.guide.GuideBlock;
import dev.siliconics.core.guide.GuidePage;
import dev.siliconics.core.guide.GuideParser;
import dev.siliconics.platform.Platform;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import org.jspecify.annotations.Nullable;

/** The pages and scenes of the book, read from {@code assets/siliconics/guide/}. Pages are in the order the book lists them. */
public final class GuideIndex {
    public static final List<String> CATEGORIES = List.of("start", "computers", "cabling", "storage", "cards", "crafting", "network", "quantum", "world", "help");

    /** Pages about things that only another mod gives a use, and the mod. The book leaves them out without it. */
    public static final Map<String, String> NEEDS = Map.of("circuit_module", "gtceu", "stocking", "gtceu");

    /** Where the files come from: the jar on a server, the resource packs on a client. */
    @FunctionalInterface
    public interface Source {
        /** A file under {@code assets/siliconics/guide/}, or nothing if there is none. */
        Optional<String> read(String path);
    }

    private final Map<String, GuidePage> pages;
    private final Map<String, GuideScene> scenes;
    private final Map<String, String> byItem = new HashMap<>();
    private static @Nullable GuideIndex bundled;

    private GuideIndex(Map<String, GuidePage> pages, Map<String, GuideScene> scenes) {
        this.pages = Collections.unmodifiableMap(pages);
        this.scenes = Collections.unmodifiableMap(scenes);
        pages.forEach((id, page) -> page.items().forEach(item -> byItem.putIfAbsent(item, id)));
        // A page that only carries an item's picture is the next best answer.
        pages.forEach((id, page) -> byItem.putIfAbsent(page.icon(), id));
    }

    public Map<String, GuidePage> pages() { return pages; }
    public Map<String, GuideScene> scenes() { return scenes; }

    /** The page that explains an item, such as {@code siliconics:crimper}, or null. */
    public @Nullable String page(String item) { return item.startsWith(Siliconics.ID + ":") ? byItem.get(item) : null; }

    /** The scenes that show an item at work: those made for it, then those on its page. */
    public List<String> scenesFor(String item) {
        Set<String> out = new LinkedHashSet<>();
        scenes.forEach((id, scene) -> { if (scene.items().contains(item)) out.add(id); });
        String page = page(item);
        if (page != null) for (GuideBlock block : pages.get(page).blocks()) if (block instanceof GuideBlock.Scene s && scenes.containsKey(s.id())) out.add(s.id());
        return List.copyOf(out);
    }

    /** The page of the English book in the jar that explains an item of this mod, or null. */
    public static @Nullable String pageFor(Item item) { return pageFor(BuiltInRegistries.ITEM.getKey(item).toString()); }
    public static @Nullable String pageFor(String item) { return bundled().page(item); }

    /** The English book in the jar. */
    public static synchronized GuideIndex bundled() {
        if (bundled == null) bundled = load(GuideIndex::jar, "en_gb");
        return bundled;
    }

    private static Optional<String> jar(String path) {
        try (InputStream in = GuideIndex.class.getResourceAsStream("/assets/" + Siliconics.ID + "/guide/" + path)) {
            return in == null ? Optional.empty() : Optional.of(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Reads the whole book. A page that {@code language} lacks is taken from British or American English. */
    public static GuideIndex load(Source source, String language) {
        List<Map.Entry<String, GuidePage>> read = new ArrayList<>();
        for (String id : list(source, "pages.txt")) {
            if (NEEDS.containsKey(id) && !Platform.GET.modLoaded(NEEDS.get(id))) continue;
            Map.Entry<String, GuidePage> page = null;
            for (String lang : new String[] {language, "en_gb", "en_us"}) {
                String path = lang + "/" + id + ".md";
                Optional<String> found = source.read(path);
                if (found.isPresent()) { page = Map.entry(id, GuideParser.parse(path, found.get())); break; }
            }
            if (page == null) throw new IllegalStateException("The guide lists a page that is not there: " + id);
            read.add(page);
        }
        read.sort(Comparator.<Map.Entry<String, GuidePage>>comparingInt(e -> CATEGORIES.indexOf(e.getValue().category())).thenComparingInt(e -> e.getValue().order()));
        Map<String, GuidePage> pages = new LinkedHashMap<>();
        read.forEach(e -> pages.put(e.getKey(), e.getValue()));
        Map<String, GuideScene> scenes = new LinkedHashMap<>();
        for (String id : list(source, "scenes.txt")) {
            String path = "scenes/" + id + ".json";
            scenes.put(id, GuideScene.parse(path, source.read(path).orElseThrow(() -> new IllegalStateException("The guide lists a scene that is not there: " + id))));
        }
        return new GuideIndex(pages, scenes);
    }

    private static List<String> list(Source source, String path) {
        return source.read(path).orElseThrow(() -> new IllegalStateException("The guide has no " + path)).lines().map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}
