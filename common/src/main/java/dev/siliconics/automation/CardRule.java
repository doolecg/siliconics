package dev.siliconics.automation;

import dev.siliconics.core.ResKey;
import dev.siliconics.mc.Stacks;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * What one card lets through: what one of its samples names or one of the filters in its module slots lets in, or all but that.
 * It is worked out once, because a card asks it for each of ten thousand kinds.
 */
final class CardRule {
    private final @Nullable Object settings, modules;
    private final boolean deny, fuzzy;
    private final List<ResKey> samples;
    private final Set<ResKey> named;
    private final List<Filter> filters;
    private final @Nullable Set<ResKey> names;
    private @Nullable List<Predicate<ResKey>> wants;

    CardRule(ItemStack card) {
        settings = Stacks.get(card, Automation.SETTINGS.get());
        modules = Stacks.get(card, Automation.MODULES.get());
        CardSettings s = CardItem.settings(card);
        deny = s.deny();
        fuzzy = CardItem.fuzzy(card);
        samples = s.filter().stream().limit(CardItem.samples(card)).toList();
        named = new HashSet<>(samples);
        filters = CardItem.modules(card).stream().map(Filter::of).filter(f -> !f.isEmpty()).toList();
        names = readNames();
    }

    /** Whether this is still what the card says. Both parts are replaced, never changed in place. */
    boolean of(ItemStack card) { return Stacks.get(card, Automation.SETTINGS.get()) == settings && Stacks.get(card, Automation.MODULES.get()) == modules; }

    /** Whether the card names nothing at all, and lets everything through. */
    boolean open() { return samples.isEmpty() && filters.isEmpty(); }
    /** Whether it lets through things that nobody named. */
    boolean broad() { return open() || deny || filters.stream().anyMatch(Filter::broad); }

    boolean passes(ResKey key) {
        if (open()) return true;
        return found(key) != deny;
    }
    private boolean found(ResKey key) {
        if (named.contains(key)) return true;
        if (fuzzy) for (ResKey sample : samples) if (CardItem.same(sample, key, true)) return true;
        for (Filter f : filters) if (f.passes(key)) return true;
        return false;
    }

    /** The only things that can pass, or null if there may be others. */
    @Nullable Set<ResKey> names() { return names; }
    private @Nullable Set<ResKey> readNames() {
        if (broad() || fuzzy && !samples.isEmpty()) return null;
        Set<ResKey> out = new LinkedHashSet<>(samples);
        for (Filter f : filters) {
            Set<ResKey> more = f.names();
            if (more == null) return null;
            for (ResKey key : more) if (f.passes(key)) out.add(key);
        }
        return out;
    }

    /** What the card keeps an amount of: each sample, and each line of its filters. */
    int wants() { return each().size(); }
    /** Which of them this counts for, or -1. The first that names it, as two would pull it to and fro. */
    int want(ResKey key) {
        List<Predicate<ResKey>> all = each();
        for (int i = 0; i < all.size(); i++) if (all.get(i).test(key)) return i;
        return -1;
    }
    private List<Predicate<ResKey>> each() {
        if (wants == null) {
            wants = new ArrayList<>();
            for (ResKey sample : samples) wants.add(key -> CardItem.same(sample, key, fuzzy));
            for (Filter f : filters) if (!f.deny()) wants.addAll(f.each());
        }
        return wants;
    }
}
