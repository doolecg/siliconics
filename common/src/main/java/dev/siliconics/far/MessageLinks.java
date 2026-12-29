package dev.siliconics.far;

import dev.siliconics.Text;
import dev.siliconics.comms.Comms;
import dev.siliconics.comms.CommsData.MessageLink;
import dev.siliconics.comms.CommsData.Request;
import dev.siliconics.comms.CommsData;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.comms.Address;
import dev.siliconics.core.comms.Refusal;
import dev.siliconics.core.security.Right;
import dev.siliconics.far.DishEntity.Dish;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.GlobalPos;
import dev.siliconics.network.Networks;
import dev.siliconics.security.Defence;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/**
 * Links between the bases of two players that carry messages and nothing else. One player asks, and somebody with rights on
 * the other side agrees. Neither learns where the other base is.
 */
public final class MessageLinks {
    /** Requests one player can have open, and how long each lasts, in milliseconds. */
    private static final int OPEN = 5;
    private static final long LASTS = 7L * 24 * 60 * 60 * 1_000;

    private MessageLinks() {}

    /** The device at the other end of a message-only link, or 0. */
    public static long partner(MinecraftServer server, long device) {
        MessageLink l = CommsData.of(server).link(device);
        return l == null ? 0 : l.other(device);
    }
    static boolean taken(Networks n, long device) {
        Networks.Entry e = n.entry(device);
        FarData far = FarData.of(n.server());
        return far.dishes.containsKey(device) || e != null && far.links.containsKey(e.pos()) || partner(n.server(), device) != 0;
    }
    private static List<Request> requests(MinecraftServer server) { return CommsData.of(server).requests(System.currentTimeMillis(), LASTS); }

    // ------------------------------------------------------------------ asking
    /**
     * Asks the owner of a dish for a link to this one. Returns why not as a translation key, or null when it was sent. It is
     * also sent when no dish has that address, or none that is free and in range: another answer would tell a stranger where a
     * base is.
     */
    public static @Nullable String ask(EntityPlayerMP player, Dish dish, String address) {
        Networks n = dish.networks();
        if (!n.allows(player, dish.id(), Right.REWIRE)) return "siliconics.refused.rewire";
        if (taken(n, dish.id())) return "siliconics.dish.taken";
        long to = Address.number(address.strip());
        if (to < 0) return "siliconics.comms.ask.address";
        return send(n, player, true, dish.id(), sees(n, dish.id(), to) ? to : 0, Address.text(to));
    }
    private static boolean sees(Networks n, long dish, long other) {
        Networks.Entry to = n.entry(other);
        return other != dish && to != null && to.kind().equals(Dish.KIND) && !taken(n, other) && reaches(n, dish, other);
    }
    private static boolean reaches(Networks n, long one, long two) {
        GlobalPos from = n.entry(one).pos(), to = n.entry(two).pos();
        return from.dimension().equals(to.dimension()) && Dishes.distance(from, to) <= Math.min(Relays.reach(n, one), Relays.reach(n, two));
    }

    /** The same for two entangled links. The player has stood at the other one, so there is nothing to hide. */
    static @Nullable String ask(EntityPlayerMP player, LinkEntity link, GlobalPos target) {
        Networks n = link.device().networks();
        long to = n.entries().stream().filter(e -> e.pos().equals(target) && e.kind().equals(LinkEntity.KIND)).mapToLong(Networks.Entry::id).findFirst().orElse(0);
        if (to == 0) return "siliconics.link.gone";
        if (taken(n, link.device().id()) || taken(n, to)) return "siliconics.comms.ask.taken";
        return send(n, player, false, link.device().id(), to, "");
    }

    private static @Nullable String send(Networks n, EntityPlayerMP player, boolean radio, long from, long to, String address) {
        MinecraftServer server = n.server();
        Refusal why = Comms.may(server, player.getUniqueID());
        if (why == null && !Comms.take(n, player.getUniqueID())) why = Refusal.TOO_FAST;
        if (why != null) return "siliconics." + Comms.key(why);
        // Those that nobody sees count too, or the limit would tell which are which.
        if (requests(server).stream().filter(r -> r.player().equals(player.getUniqueID()) && r.from() != from).count() >= OPEN) return "siliconics.comms.ask.many";
        CommsData data = CommsData.of(server);
        data.removeRequests(r -> r.from() == from);
        data.add(new Request(n.newRunId(), radio, from, to, address, player.getUniqueID(), System.currentTimeMillis()));
        return null;
    }

    /** The address that a dish has asked for, or empty. */
    static String asked(MinecraftServer server, long dish) { return requests(server).stream().filter(r -> r.from() == dish).map(Request::address).findFirst().orElse(""); }
    /** Takes back what was asked from this device. */
    static void takeBack(MinecraftServer server, long device) { CommsData.of(server).removeRequests(r -> r.from() == device); }

    // ------------------------------------------------------------------ answering
    /** The requests that a computer shows: those for a device of its network, but none from a player it blocks. */
    public static List<Request> open(Computer at) {
        Networks n = at.networks();
        var blocked = at.os() == null ? Map.of() : at.os().mail().blocked();
        long network = n.graph().networkId(at.id());
        return requests(n.server()).stream().filter(r -> r.to() != 0 && n.graph().networkId(r.to()) == network && !blocked.containsKey(r.player())).toList();
    }

    /** Agrees to a request or turns it down. Returns why not as a translation key, or null when done. */
    public static @Nullable String answer(EntityPlayerMP player, Computer at, int id, boolean yes) {
        Networks n = at.networks();
        Request r = open(at).stream().filter(x -> x.id() == id).findFirst().orElse(null);
        if (r == null) return "siliconics.comms.ask.gone";
        if (!n.allows(player, r.to(), Right.REWIRE)) return "siliconics.refused.rewire";
        CommsData data = CommsData.of(n.server());
        if (!yes) {
            data.removeRequests(x -> x.id() == id);
            return null;
        }
        Networks.Entry from = n.entry(r.from()), to = n.entry(r.to());
        if (from == null || to == null) return "siliconics.comms.ask.gone";
        if (taken(n, r.from()) || taken(n, r.to())) return "siliconics.comms.ask.taken";
        if (r.radio() ? !reaches(n, r.from(), r.to()) : Links.outOfReach(from.pos(), to.pos()) != null) return "siliconics.comms.ask.far";
        data.add(new MessageLink(r.id(), r.radio(), r.from(), r.to()));
        data.removeRequests(x -> r.from() == x.from() || r.from() == x.to() || r.to() == x.from() || r.to() == x.to());
        Relays.tick(n.server());
        return null;
    }

    /** Ends the message-only link of a device, whichever side asks. */
    static void end(MinecraftServer server, long device) {
        CommsData data = CommsData.of(server);
        MessageLink l = data.link(device);
        if (l != null) data.remove(l);
    }

    // ------------------------------------------------------------------ for operators
    /** Any link between two dishes or two entangled links. */
    public record Listed(int id, String kind, Networks.Entry a, Networks.Entry b) {}

    public static List<Listed> list(MinecraftServer server) {
        Networks n = Networks.of(server);
        FarData far = FarData.of(server);
        List<Listed> out = new ArrayList<>();
        far.dishes.forEach((dish, pair) -> { if (dish < pair.partner()) add(out, n, pair.bridge(), "relay", dish, pair.partner()); });
        far.links.forEach((at, bound) -> {
            FarData.Bound other = FarData.isLink(bound.target().block()) ? far.links.get(bound.target().pos()) : null;
            if (other != null && bound.device() < other.device()) add(out, n, bound.bridge(), "quantum", bound.device(), other.device());
        });
        for (MessageLink l : CommsData.of(server).links()) add(out, n, l.id(), l.radio() ? "relay_messages" : "quantum_messages", l.a(), l.b());
        out.sort(Comparator.comparingInt(Listed::id));
        return out;
    }
    private static void add(List<Listed> out, Networks n, int id, String kind, long a, long b) {
        if (n.entry(a) != null && n.entry(b) != null) out.add(new Listed(id, kind, n.entry(a), n.entry(b)));
    }
    public static Component line(MinecraftServer server, Listed l) { return Text.of("comms.command.link", l.id, Text.of("comms.link." + l.kind), end(server, l.a), end(server, l.b)); }
    private static Component end(MinecraftServer server, Networks.Entry e) {
        BlockPos at = e.pos().pos();
        return Text.of("comms.command.end", Defence.name(server, e.owner()), at.getX(), at.getY(), at.getZ(), e.pos().dimension().location().toString());
    }

    /** Ends any of the links that {@link #list} gives. */
    public static boolean cut(MinecraftServer server, int id) {
        Networks n = Networks.of(server);
        Listed l = list(server).stream().filter(x -> x.id == id).findFirst().orElse(null);
        if (l == null) return false;
        switch (l.kind) {
            case "relay" -> Dishes.drop(n, l.a.id());
            case "quantum" -> Links.unbind(server, l.a.pos());
            default -> end(server, l.a.id());
        }
        Relays.tick(server);
        return true;
    }

    /** Who a device belongs to, for the other side. */
    static String owner(Networks n, long device) { return Defence.name(n.server(), Comms.owner(n, device)); }
}
