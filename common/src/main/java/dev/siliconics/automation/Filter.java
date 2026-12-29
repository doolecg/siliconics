package dev.siliconics.automation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.Ids;
import dev.siliconics.mc.Kind;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TagKey;
import dev.siliconics.network.GraphCodecs;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.jspecify.annotations.Nullable;

/**
 * What is written on a filter item: things, tags and mods, and what it does with them. It never changes, so that cards and
 * terminals may share one. Tags are asked at the thing itself, so a reload of the data packs needs nothing here.
 */
public final class Filter {
    /** How many samples a list filter has room for, how many lines an advanced one has, and how long the name of a tag or mod may be. */
    public static final int SAMPLES = 27, LINES = 64, LONGEST = 128;

    /**
     * One line.
     *
     * @param keys the thing it names. A full bucket in a list filter stands for its fluid as well. Empty for a tag or mod
     * @param text {@code #namespace:path} or {@code @mod}, or empty for a thing
     * @param not  whether it keeps out what it names
     */
    public record Line(List<ResKey> keys, String text, boolean not) {
        static final Codec<Line> CODEC = RecordCodecBuilder.create(i -> i.group(
                GraphCodecs.KEY.listOf().optionalFieldOf("keys", List.of()).forGetter(Line::keys),
                Codec.STRING.optionalFieldOf("text", "").forGetter(Line::text),
                Codec.BOOL.optionalFieldOf("not", false).forGetter(Line::not)).apply(i, Line::new));

        public Line { keys = List.copyOf(keys); }
        public static Line of(ResKey... keys) { return new Line(List.of(keys), "", false); }
        public static Line of(String text) { return new Line(List.of(), text, false); }
        public Line turned() { return new Line(keys, text, !not); }

        public boolean tag() { return text.startsWith("#"); }
        public boolean mod() { return text.startsWith("@"); }
        /** The tag it names, or null. */
        public @Nullable ResourceLocation tagId() { return tag() ? Ids.tryParse(text.substring(1)) : null; }
        boolean valid() { return keys.isEmpty() ? text.length() <= LONGEST && (mod() && text.length() > 1 || tagId() != null) : text.isEmpty(); }
        boolean same(Line other) { return keys.equals(other.keys) && text.equals(other.text); }
    }

    /** Things sorted by the way they are named, so that asking for one does not go through every line. */
    private static final class Named {
        private final Set<ResKey> keys = new HashSet<>();
        private final Set<String> mods = new HashSet<>();
        private final List<TagKey<Item>> items = new ArrayList<>();
        private final List<TagKey<Fluid>> fluids = new ArrayList<>();
        private final boolean kindOnly;

        Named(boolean kindOnly) { this.kindOnly = kindOnly; }

        void add(Line line) {
            for (ResKey key : line.keys) keys.add(plain(key));
            if (line.mod()) mods.add(line.text.substring(1));
            ResourceLocation tag = line.tagId();
            if (tag == null) return;
            items.add(TagKey.create(Registries.ITEM, tag));
            fluids.add(TagKey.create(Registries.FLUID, tag));
        }
        private ResKey plain(ResKey key) { return kindOnly && key.hasData() ? new ResKey(key.kind(), key.id(), "") : key; }

        boolean has(ResKey key) {
            if (!keys.isEmpty() && keys.contains(plain(key))) return true;
            if (!mods.isEmpty() && mods.contains(key.id().substring(0, Math.max(0, key.id().indexOf(':'))))) return true;
            if (items.isEmpty()) return false;
            if (key.kind() == ResKey.Kind.ITEM) {
                Kind kind = Keys.item(key);
                if (kind == null) return false;
                ItemStack one = kind.stack(1);
                for (TagKey<Item> tag : items) if (Stacks.is(one, tag)) return true;
            } else if (key.kind() == ResKey.Kind.FLUID) {
                Fluid fluid = Keys.fluid(key);
                if (fluid != null) for (TagKey<Fluid> tag : fluids) if (fluid.builtInRegistryHolder().is(tag)) return true;
            }
            return false;
        }
    }

    public static final Filter EMPTY = new Filter(List.of(), false, false);
    public static final Codec<Filter> CODEC = RecordCodecBuilder.create(i -> i.group(
            Line.CODEC.listOf().optionalFieldOf("lines", List.of()).forGetter(Filter::lines),
            Codec.BOOL.optionalFieldOf("deny", false).forGetter(Filter::deny),
            Codec.BOOL.optionalFieldOf("kind_only", false).forGetter(Filter::kindOnly)).apply(i, Filter::new));

    private final List<Line> lines;
    private final boolean deny, kindOnly;
    private final Named in, out;
    /** Whether no line lets anything in by name, so that all passes which none keeps out. */
    private final boolean open;

    /**
     * @param deny     whether everything passes but what the lines name
     * @param kindOnly whether extra data, such as damage or names, makes no difference
     */
    public Filter(List<Line> lines, boolean deny, boolean kindOnly) {
        this.lines = lines.stream().filter(Line::valid).limit(LINES).toList();
        this.deny = deny;
        this.kindOnly = kindOnly;
        in = new Named(kindOnly);
        out = new Named(kindOnly);
        for (Line line : this.lines) (line.not ? out : in).add(line);
        open = this.lines.stream().allMatch(Line::not);
    }

    /** What is written on this item. Nothing for one that is no filter. */
    public static Filter of(ItemStack stack) { return Stacks.getOrDefault(stack, Automation.FILTER.get(), EMPTY); }
    public void write(ItemStack stack) {
        if (equals(EMPTY)) Stacks.remove(stack, Automation.FILTER.get());
        else Stacks.set(stack, Automation.FILTER.get(), this);
    }

    public List<Line> lines() { return lines; }
    public boolean deny() { return deny; }
    public boolean kindOnly() { return kindOnly; }
    /** A filter without lines does nothing. */
    public boolean isEmpty() { return lines.isEmpty(); }
    /** Whether it lets through things that nobody named. */
    boolean broad() { return deny || open; }

    public Filter withLines(List<Line> v) { return new Filter(v, deny, kindOnly); }
    public Filter withDeny(boolean v) { return new Filter(lines, v, kindOnly); }
    public Filter withKindOnly(boolean v) { return new Filter(lines, deny, v); }

    public boolean passes(ResKey key) { return !out.has(key) && (open || in.has(key)) != deny; }

    /** The only things that can pass, or null if there may be others. */
    @Nullable Set<ResKey> names() {
        if (broad() || kindOnly) return null;
        Set<ResKey> names = new LinkedHashSet<>();
        for (Line line : lines) {
            if (line.not) continue;
            if (line.keys.isEmpty()) return null;
            names.addAll(line.keys);
        }
        return names;
    }

    /** Each line that lets something in, as a test of its own, for a card that keeps an amount of each. */
    List<Predicate> each() {
        List<Predicate> all = new ArrayList<>();
        for (Line line : lines) {
            if (line.not) continue;
            Named one = new Named(kindOnly);
            one.add(line);
            all.add(key -> one.has(key) && !out.has(key));
        }
        return all;
    }
    interface Predicate extends java.util.function.Predicate<ResKey> {}

    @Override public boolean equals(Object o) { return this == o || o instanceof Filter f && deny == f.deny && kindOnly == f.kindOnly && lines.equals(f.lines); }
    @Override public int hashCode() { return 31 * lines.hashCode() + (deny ? 2 : 0) + (kindOnly ? 1 : 0); }
}
