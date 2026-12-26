package dev.siliconics.automation;

import dev.siliconics.core.ResKey;
import dev.siliconics.core.craft.Recipe;
import dev.siliconics.network.Network;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;

/**
 * The cards of one network, sorted so that a card finds its partners without asking every other card. A network is built
 * again when a card changes, and its book with it.
 */
final class CardBook {
    private record Block(GlobalPos at, CardKind kind) {}

    private final Map<CardKind, Map<Mode, List<CardRun>>> all = new EnumMap<>(CardKind.class);
    /** Export cards by each of their samples, and those that take more than they name. */
    private final Map<ResKey, List<CardRun>> exports = new HashMap<>();
    private final Map<CardKind, List<CardRun>> open = new EnumMap<>(CardKind.class);
    private final Map<Block, CardRun> stores = new HashMap<>();
    /** The sticks in all machine cards of a group. Any of them may do the work. */
    private final Map<String, List<Recipe>> groups = new HashMap<>();

    private CardBook(Network network) {
        List<CardRun> cards = new ArrayList<>();
        PortPlate.each(network, cards::add);
        cards.sort(Comparator.<CardRun>comparingInt(r -> r.settings().priority()).reversed());
        for (CardRun r : cards) {
            CardKind kind = r.kind();
            String group = r.settings().maker().toLowerCase(Locale.ROOT);
            if (kind == CardKind.MACHINE && !group.isBlank()) for (ItemStack stick : CardItem.sticks(r.card())) {
                Recipe recipe = RecipeStick.read(stick);
                if (recipe != null && !recipe.fabricated()) groups.computeIfAbsent(group, g -> new ArrayList<>()).add(recipe);
            }
            if (kind == null || kind.modes().isEmpty()) continue;
            Mode mode = r.settings().mode();
            all.computeIfAbsent(kind, k -> new EnumMap<>(Mode.class)).computeIfAbsent(mode, m -> new ArrayList<>()).add(r);
            if (mode == Mode.EXPORT) {
                Set<ResKey> samples = r.samples();
                if (samples == null) open.computeIfAbsent(kind, k -> new ArrayList<>()).add(r);
                else for (ResKey key : samples) exports.computeIfAbsent(key, k -> new ArrayList<>()).add(r);
            }
            if (mode == Mode.STORE) stores.merge(new Block(r.at(), kind), r, CardBook::older);
        }
    }

    static CardBook of(Network network) { return network.memo(CardBook.class, CardBook::new); }

    private static CardRun older(CardRun a, CardRun b) {
        int order = Long.compare(a.device().id(), b.device().id());
        return order < 0 || order == 0 && a.slot < b.slot ? a : b;
    }

    /** The same list every time, so that it can be compared. */
    List<Recipe> group(String name) { return groups.getOrDefault(name.toLowerCase(Locale.ROOT), List.of()); }

    /** Cards of a kind and mode, the highest priority first. */
    List<CardRun> cards(CardKind kind, Mode mode) { return all.getOrDefault(kind, Map.of()).getOrDefault(mode, List.of()); }

    /** Export cards that may want any of these, the highest priority first. */
    List<CardRun> exports(CardKind kind, Set<ResKey> keys) {
        Set<CardRun> out = new LinkedHashSet<>(open.getOrDefault(kind, List.of()));
        boolean mixed = false;
        for (ResKey key : keys) {
            List<CardRun> more = exports.getOrDefault(key, List.of());
            mixed |= !out.isEmpty() && !more.isEmpty();
            for (CardRun r : more) if (r.kind() == kind) out.add(r);
        }
        List<CardRun> sorted = new ArrayList<>(out);
        if (mixed) sorted.sort(Comparator.<CardRun>comparingInt(r -> r.settings().priority()).reversed());
        return sorted;
    }

    /** Of all cards that store this block, the one that offers it. Two would count its contents twice. */
    CardRun store(CardRun any) { return stores.getOrDefault(new Block(any.at(), any.kind()), any); }
}
