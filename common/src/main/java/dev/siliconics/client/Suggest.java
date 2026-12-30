package dev.siliconics.client;

import dev.siliconics.ChemicalItem;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.comms.Comms;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.cron.Task;
import dev.siliconics.core.cron.Typing;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.Fonts;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.InputConstants;
import dev.siliconics.mc.KeyEvent;
import dev.siliconics.mc.Kind;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TagKey;
import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import org.jspecify.annotations.Nullable;

/** The list below the cursor with what the word at hand could become: items with their pictures, hosts, or words of the language. */
public final class Suggest {
    private static final int ROWS = 7, ROW = 12, MOST = 60, WIDEST = 230, ICON = 13;

    /** @param name what players call it, or nothing if the word says it all */
    private record Entry(String word, ItemStack icon, Component name) {
        static Entry word(String word) { return new Entry(word, ItemStack.EMPTY, Component.empty()); }
    }

    private final List<Entry> entries;
    private final Consumer<String> take;
    private final String typed;
    private final int x, y, w, h;
    private int chosen, scroll;
    /** Whether the player has gone through the list, after which Enter takes a word instead of starting a line. */
    private boolean picked;

    private Suggest(List<Entry> entries, String typed, Consumer<String> take, FontRenderer font, int x, int top, int bottom, int right, int floor) {
        this.entries = entries;
        this.typed = typed;
        this.take = take;
        int wide = entries.stream().mapToInt(e -> ICON + Fonts.width(font, e.word) + (e.name.getString().isEmpty() ? 0 : 8 + Fonts.width(font, e.name))).max().orElse(0) + 8;
        w = Math.clamp(wide, 60, WIDEST);
        h = Math.min(ROWS, entries.size()) * ROW + 2;
        this.x = Math.max(2, Math.min(x, right - w));
        // Above the line if there is no room below it.
        y = bottom + h <= floor ? bottom : top - h;
    }

    /**
     * @param take gets the whole word that was chosen
     * @param top and {@code bottom} of the line it belongs to
     * @param right and {@code floor} the edges it must not cross
     * @return nothing if there is nothing to suggest
     */
    static @Nullable Suggest of(Typing.Next next, List<String> hosts, Map<String, String> contacts, List<Comms.Near> near, Consumer<String> take, FontRenderer font, int x, int top, int bottom, int right, int floor) {
        String typed = next.typed();
        List<Entry> out = new ArrayList<>();
        if (next.slot() == Typing.Slot.PLACE || next.slot() == Typing.Slot.HOST) {
            int colon = typed.indexOf(':');
            Stream<String> places = next.slot() == Typing.Slot.HOST ? hosts.stream()
                    : colon > 0 ? Stream.of("top", "bottom", "north", "south", "east", "west").map(s -> typed.substring(0, colon + 1) + s)
                    : Stream.concat(Stream.of(Task.STORE), hosts.stream());
            places.filter(p -> p.startsWith(typed)).map(Entry::word).forEach(out::add);
        }
        if (next.slot() == Typing.Slot.CONTACT) {
            contacts.forEach((name, address) -> { if (name.startsWith(typed)) out.add(new Entry(name, ItemStack.EMPTY, Component.literal(address))); });
            near.stream().filter(c -> !contacts.containsValue(c.address()) && (c.address().startsWith(typed) || c.name().toLowerCase(Locale.ROOT).contains(typed)))
                    .map(c -> new Entry(c.address(), ItemStack.EMPTY, c.name().isEmpty() ? Text.of("comms.computers.unnamed") : Component.literal(c.name()))).forEach(out::add);
        }
        next.words().stream().filter(word -> word.startsWith(typed)).map(Entry::word).forEach(out::add);
        if (!typed.isEmpty() && next.slot() == Typing.Slot.ITEM) {
            if (typed.startsWith("#")) tags(typed, out);
            else things(typed, items(), out);
        }
        if (next.slot() == Typing.Slot.FLUID) things(typed, fluids(), out);
        // A word that is finished needs no list.
        if (out.isEmpty() || out.size() == 1 && out.getFirst().word.equals(typed)) return null;
        return new Suggest(out, typed, take, font, x, top, bottom, right, floor);
    }

    /** What a filter can name: tags after {@code #}, mods after {@code @}, and otherwise items, fluids and chemicals. */
    public static @Nullable Suggest filter(String typed, Consumer<String> take, FontRenderer font, int x, int top, int bottom, int right, int floor) {
        List<Entry> out = new ArrayList<>();
        if (typed.startsWith("#")) {
            Stream.concat(BuiltInRegistries.ITEM.getTagNames().map(TagKey::location), BuiltInRegistries.FLUID.getTagNames().map(TagKey::location)).distinct().map(id -> "#" + id)
                    .filter(t -> t.contains(typed.substring(1))).sorted(Comparator.comparing((String t) -> !t.startsWith(typed)).thenComparing(String::length).thenComparing(t -> t))
                    .limit(MOST).map(t -> new Entry(t, ItemStack.EMPTY, count(t))).forEach(out::add);
        } else if (typed.startsWith("@")) {
            Stream.concat(BuiltInRegistries.ITEM.keySet().stream(), BuiltInRegistries.FLUID.keySet().stream()).map(id -> "@" + id.getNamespace()).distinct()
                    .filter(m -> m.contains(typed.substring(1))).sorted(Comparator.comparing((String m) -> !m.startsWith(typed)).thenComparing(m -> m))
                    .limit(MOST).map(m -> new Entry(m, ItemStack.EMPTY, count(m))).forEach(out::add);
        } else if (!typed.isEmpty()) things(typed.replace(' ', '_'), Stream.concat(Stream.concat(items(), fluids()), chemicals()), out);
        return out.isEmpty() || out.size() == 1 && out.getFirst().word.equals(typed) ? null : new Suggest(out, typed, take, font, x, top, bottom, right, floor);
    }
    /** What a filter can name after this example: the item, what it holds, its tags and its mod. */
    public static Suggest example(ItemStack stack, @Nullable ResKey inside, Consumer<String> take, FontRenderer font, int x, int top, int bottom, int right, int floor) {
        List<Entry> out = new ArrayList<>();
        ResourceLocation id = Kind.of(stack).id();
        out.add(new Entry(shorter(id), stack, Text.of("filter.this_item")));
        Stream<ResourceLocation> tags = Stacks.getTags(stack).map(t -> t.location());
        Fluid holds = inside == null ? null : Keys.fluid(inside);
        if (inside != null && holds == null) out.add(new Entry(inside.id(), ItemStack.EMPTY, Text.of("filter.this_chemical")));
        if (holds != null) {
            out.add(new Entry(shorter(BuiltInRegistries.FLUID.getKey(holds)), ItemStack.EMPTY, Text.of("filter.this_fluid")));
            tags = Stream.concat(tags, holds.builtInRegistryHolder().tags().map(t -> t.location()));
        }
        tags.distinct().map(t -> "#" + t).sorted(Comparator.comparing((String t) -> !t.startsWith("#c:")).thenComparing(t -> t)).map(t -> new Entry(t, ItemStack.EMPTY, count(t))).forEach(out::add);
        out.add(new Entry("@" + id.getNamespace(), ItemStack.EMPTY, count("@" + id.getNamespace())));
        return new Suggest(out, "", take, font, x, top, bottom, right, floor);
    }
    /** How many things a tag or a mod stands for. */
    public static Component count(String name) {
        if (name.startsWith("@")) {
            String mod = name.substring(1);
            return Text.of("filter.items", Text.count(BuiltInRegistries.ITEM.keySet().stream().filter(id -> id.getNamespace().equals(mod)).count()));
        }
        ResourceLocation id = Ids.tryParse(name.substring(1));
        if (id == null) return Component.empty();
        int items = Stacks.all(TagKey.create(Registries.ITEM, id)).size();
        return items > 0 ? Text.of("filter.items", Text.count(items)) : Text.of("filter.fluids", Text.count(BuiltInRegistries.FLUID.getTag(TagKey.create(Registries.FLUID, id)).map(t -> t.size()).orElse(0)));
    }

    /** One of every kind of item, as the creative tabs know them. */
    private static Stream<ItemStack> every() {
        return BuiltInRegistries.ITEM.stream().filter(i -> i != Items.AIR).flatMap(i -> {
            if (!i.getHasSubtypes()) return Stream.of(new ItemStack(i));
            NonNullList<ItemStack> all = NonNullList.create();
            i.getSubItems(CreativeTabs.SEARCH, all);
            return Stream.concat(Stream.of(new ItemStack(i)), all.stream()).filter(s -> !s.isEmpty()).map(Kind::of).distinct().map(k -> k.stack(1));
        });
    }
    private static Stream<Entry> items() {
        return every().map(s -> new Entry(shorter(Kind.of(s).id()), s, Stacks.getHoverName(s)));
    }
    /** Flowing water is no fluid of its own to a player. */
    private static Stream<Entry> fluids() {
        return BuiltInRegistries.FLUID.stream().filter(f -> f.defaultFluidState().isSource())
                .map(f -> new Entry(shorter(BuiltInRegistries.FLUID.getKey(f)), f.bucket(), f.getName()));
    }

    /** One with the name of a fluid is found as that fluid, and a filter takes both. */
    private static Stream<Entry> chemicals() {
        return Platform.GET.chemicals().all().stream().filter(key -> Keys.fluid(ResKey.fluid(key.id())) == null).map(key -> new Entry(key.id(), ChemicalItem.of(key), Platform.GET.chemicals().name(key)));
    }

    private static String shorter(ResourceLocation id) { return id.getNamespace().equals("minecraft") ? id.getPath() : id.toString(); }
    private static void tags(String typed, List<Entry> out) {
        BuiltInRegistries.ITEM.getTagNames().map(t -> t.location()).map(id -> "#" + (id.getNamespace().equals("c") ? id.getPath() : id.toString()))
                .filter(t -> t.contains(typed.substring(1))).sorted(Comparator.comparing((String t) -> !t.startsWith(typed)).thenComparing(String::length).thenComparing(t -> t))
                .limit(MOST).map(Entry::word).forEach(out::add);
    }
    /** The best fit first: an id that starts like it, then a later word of the id, then the name in the player's language. */
    private static void things(String typed, Stream<Entry> all, List<Entry> out) {
        record Found(Entry entry, int rank) {}
        all.map(e -> new Found(e, rank(e, typed))).filter(f -> f.rank >= 0)
                .sorted(Comparator.comparingInt(Found::rank).thenComparingInt(f -> f.entry.word.length()).thenComparing(f -> f.entry.word))
                .limit(MOST).map(Found::entry).forEach(out::add);
    }
    private static int rank(Entry e, String typed) {
        // The number at the end of wool:14 is no name.
        String path = e.word.substring(e.word.indexOf(':') + 1);
        if (path.matches("\\d+")) path = e.word;
        if (e.word.startsWith(typed) || path.startsWith(typed)) return 0;
        if (path.contains("_" + typed)) return 1;
        // A name is two words where an id has a line between them.
        if (e.name.getString().toLowerCase(Locale.ROOT).contains(typed.replace('_', ' '))) return 2;
        return e.word.contains(typed) ? 3 : -1;
    }

    // ------------------------------------------------------------------ using it
    private void choose(int to) {
        chosen = Math.floorMod(to, entries.size());
        scroll = Math.clamp(scroll, Math.max(0, chosen - ROWS + 1), chosen);
        picked = true;
    }
    /**
     * Tab takes the marked word, and the arrows mark another.
     * @param line whether it belongs to a field of one line. Elsewhere the arrows move the cursor until a word is begun.
     */
    public boolean key(KeyEvent event, boolean line) {
        boolean free = line || !typed.isEmpty();
        if (event.isDown() && free) choose(chosen + 1);
        else if (event.isUp() && free) choose(chosen - 1);
        else if (event.key() == InputConstants.KEY_TAB || event.isConfirmation() && picked) take();
        else return false;
        return true;
    }
    /** Takes the marked word. */
    public void take() { take.accept(entries.get(chosen).word); }
    public boolean over(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    public void click(double my) { take.accept(entries.get(Math.clamp((int) (my - y - 1) / ROW + scroll, 0, entries.size() - 1)).word); }
    public void scroll(double by) { scroll = Math.clamp(scroll - (int) Math.signum(by), 0, Math.max(0, entries.size() - ROWS)); }

    public void draw(GuiGraphicsExtractor g, FontRenderer font, int mx, int my) {
        g.nextStratum();
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, Theme.RIM);
        g.fill(x, y, x + w, y + h, Theme.HEADER);
        for (int i = 0; i < ROWS && i + scroll < entries.size(); i++) {
            Entry e = entries.get(i + scroll);
            int at = y + 1 + i * ROW;
            boolean marked = i + scroll == chosen;
            if (marked || over(mx, my) && my >= at && my < at + ROW) g.fill(x, at, x + w, at + ROW, marked ? Theme.EDGE : Theme.PLATE);
            int left = x + 3;
            if (!e.icon.isEmpty()) {
                g.pose().pushMatrix();
                g.pose().translate(left - 1, at);
                g.pose().scale(0.75f, 0.75f);
                g.fakeItem(e.icon, 0, 0);
                g.pose().popMatrix();
                left += ICON;
            }
            Component word = Theme.fit(font, Component.literal(e.word), x + w - 4 - left);
            Theme.text(g, font, word, left, at + 2, marked ? Theme.GOLD : Theme.TEXT);
            left += Fonts.width(font, word) + 8;
            if (x + w - 4 - left > 24) Theme.text(g, font, Theme.fit(font, e.name, x + w - 4 - left), left, at + 2, Theme.DIM);
        }
        if (entries.size() > ROWS) {
            int length = Math.max(6, (h - 2) * ROWS / entries.size()), from = (h - 2 - length) * scroll / (entries.size() - ROWS);
            g.fill(x + w - 2, y + 1 + from, x + w, y + 1 + from + length, Theme.DIM);
        }
    }
}
