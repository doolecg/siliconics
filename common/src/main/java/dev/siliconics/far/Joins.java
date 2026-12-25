package dev.siliconics.far;

import dev.siliconics.comms.CommsData;
import dev.siliconics.comms.CommsData.Served;
import dev.siliconics.network.Networks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;

/**
 * What dishes and entangled links join for messages. Their joins in the graph are cut as soon as one end unloads, so messages
 * go by what was last seen of both ends.
 *
 * @param open joins that work, for each device they start at
 * @param all the same with those that do not work now
 * @param bridges the joins in the graph that these stand in for
 */
public record Joins(Map<Long, List<Long>> open, Map<Long, List<Long>> all, Set<Integer> bridges) {
    /** Counts up whenever dishes or links are paired or parted. */
    public static long version(MinecraftServer server) { return FarData.of(server).version; }

    public static Joins of(Networks n, CommsData comms) {
        FarData far = FarData.of(n.server());
        Joins out = new Joins(new HashMap<>(), new HashMap<>(), new HashSet<>());
        far.dishes.forEach((dish, pair) -> {
            out.bridges.add(pair.bridge());
            out.bridges.add(pair.hub());
            if (dish < pair.partner()) out.add(dish, pair.partner(), radio(n, comms, dish, pair.partner()));
        });
        far.links.forEach((at, bound) -> {
            if (!FarData.isLink(bound.target().block())) return;
            out.bridges.add(bound.bridge());
            FarData.Bound other = far.links.get(bound.target().pos());
            if (other != null && bound.device() != 0 && bound.device() < other.device()) out.add(bound.device(), other.device(), quantum(n, comms, bound.device(), other.device()));
        });
        for (CommsData.MessageLink l : comms.links()) out.add(l.a(), l.b(), l.radio() ? radio(n, comms, l.a(), l.b()) : quantum(n, comms, l.a(), l.b()));
        // Traffic does not pass through a computer, so its dishes are joined straight to each other.
        comms.served().forEach((dish, by) -> { if (by.hub() != 0 && by.hub() != dish) out.add(dish, by.hub(), comms.served(by.hub()) != null); });
        return out;
    }

    private void add(long a, long b, boolean works) {
        for (Map<Long, List<Long>> to : works ? List.of(open, all) : List.of(all)) {
            to.computeIfAbsent(a, k -> new ArrayList<>()).add(b);
            to.computeIfAbsent(b, k -> new ArrayList<>()).add(a);
        }
    }

    /** Whether the cards of both dishes reach. Weather makes a radio link slower, and a message is small. */
    private static boolean radio(Networks n, CommsData comms, long a, long b) {
        Served one = comms.served(a), two = comms.served(b);
        Networks.Entry from = n.entry(a), to = n.entry(b);
        return one != null && two != null && from != null && to != null && from.pos().dimension().equals(to.pos().dimension())
                && Dishes.distance(from.pos(), to.pos()) <= Math.min(one.range(), two.range());
    }
    private static boolean quantum(Networks n, CommsData comms, long a, long b) {
        Networks.Entry from = n.entry(a), to = n.entry(b);
        return from != null && to != null && (comms.lit(a) || comms.lit(b)) && reach(from.pos(), to.pos());
    }
    private static boolean reach(GlobalPos from, GlobalPos to) { return Links.outOfReach(from, to) == null; }
}
