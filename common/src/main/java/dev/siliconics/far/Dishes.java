package dev.siliconics.far;

import dev.siliconics.core.security.Right;
import dev.siliconics.far.DishEntity.Dish;
import dev.siliconics.network.Networks;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/** Which dish is pointed at which. Every change a player asks for is checked here. */
public final class Dishes {
    /** A dish that could be paired with. The name is empty unless a player gave one. */
    public record Choice(long id, String name, GlobalPos pos, int distance) {}

    private Dishes() {}

    /** Pairs two dishes. Returns why not as a translation key, or null when done. */
    public static @Nullable String pair(ServerPlayer player, Dish dish, long partner) {
        Networks n = dish.networks();
        if (!n.allows(player, dish.id(), Right.REWIRE)) return "siliconics.refused.rewire";
        Networks.Entry other = n.entry(partner);
        if (other == null || !other.kind().equals(Dish.KIND) || partner == dish.id()) return "siliconics.dish.gone";
        if (!n.allows(player, partner, Right.REWIRE)) return "siliconics.refused.rewire";
        if (!n.mayJoin(player, dish.id(), partner)) return "siliconics.refused.older";
        FarData data = FarData.of(n.server());
        if (MessageLinks.taken(n, dish.id()) || MessageLinks.taken(n, partner)) return "siliconics.dish.taken";
        GlobalPos here = n.entry(dish.id()).pos();
        if (!here.dimension().equals(other.pos().dimension())) return "siliconics.dish.dimension";
        if (distance(here, other.pos()) > Math.min(Relays.reach(n, dish.id()), Relays.reach(n, partner))) return "siliconics.dish.far";
        int bridge = n.newRunId();
        data.dishes.put(dish.id(), new FarData.Pair(partner, bridge, n.newRunId()));
        data.dishes.put(partner, new FarData.Pair(dish.id(), bridge, n.newRunId()));
        data.setDirty();
        Relays.tick(n.server());
        return null;
    }

    /** Ends the pairing of a dish. Returns why not, or null when done. */
    public static @Nullable String unpair(ServerPlayer player, Dish dish) {
        Networks n = dish.networks();
        if (!n.allows(player, dish.id(), Right.REWIRE)) return "siliconics.refused.rewire";
        drop(n, dish.id());
        MessageLinks.end(n.server(), dish.id());
        Relays.tick(n.server());
        return null;
    }

    /** The dish this one is paired with, or 0. */
    public static long partner(MinecraftServer server, long dish) {
        return FarData.of(server).partner(dish);
    }

    /** The unpaired dishes in range that this player may join to, nearest first. */
    public static List<Choice> choices(ServerPlayer player, Dish dish) {
        Networks n = dish.networks();
        Networks.Entry own = n.entry(dish.id());
        if (own == null) return List.of();
        double reach = Relays.reach(n, dish.id());
        List<Choice> out = new ArrayList<>();
        for (Networks.Entry e : n.entries()) {
            if (e.id() == dish.id() || !e.kind().equals(Dish.KIND) || MessageLinks.taken(n, e.id()) || !e.pos().dimension().equals(own.pos().dimension())) continue;
            double d = distance(own.pos(), e.pos());
            if (d > reach || d > Relays.reach(n, e.id()) || !n.allows(player, e.id(), Right.REWIRE)) continue;
            out.add(new Choice(e.id(), e.name(), e.pos(), (int) Math.round(d)));
        }
        out.sort(Comparator.comparingInt(Choice::distance));
        return out;
    }

    static double distance(GlobalPos a, GlobalPos b) { return Math.sqrt(a.pos().distSqr(b.pos())); }

    static void drop(Networks n, long dish) {
        FarData data = FarData.of(n.server());
        FarData.Pair p = data.dishes.remove(dish);
        if (p == null) return;
        data.setDirty();
        Bridges.cut(n, p.bridge());
        Bridges.cut(n, p.hub());
        FarData.Pair q = data.dishes.remove(p.partner());
        if (q != null) Bridges.cut(n, q.hub());
    }

    static void broken(Dish dish) { drop(dish.networks(), dish.id()); }
}
