package dev.siliconics.comms;

import dev.siliconics.Hooks;
import dev.siliconics.comms.CommsData.Doubt;
import dev.siliconics.comms.CommsData.Kind;
import dev.siliconics.comms.CommsData.Served;
import dev.siliconics.computer.Computer;
import dev.siliconics.core.comms.Refusal;
import dev.siliconics.core.net.PortRef;
import dev.siliconics.core.net.Reach;
import dev.siliconics.core.net.Role;
import dev.siliconics.core.net.Run;
import dev.siliconics.far.Joins;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongPredicate;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/**
 * Keeps what was last seen of the devices that messages pass, and finds the way between two computers by it.
 *
 * <p>The parts of a base unload in any order. When its generator goes first, a computer that is still there turns off although
 * nothing is wrong. So a change for the worse counts at once only if a player made it. Any other has to last while the whole
 * base is loaded.
 */
public final class CommsMap {
    /** Ticks between two looks at what is in doubt, and ticks a change for the worse has to last. */
    private static final int LOOK = 20, LASTS = 100;
    /** Answers kept at most, so that a job that tries many addresses does not fill the memory. */
    private static final int ROUTES = 10_000;

    private CommsMap() {}

    static void register() {
        Networks.watch = new Networks.Watch() {
            @Override public void changed(Networks networks, NetDevice device) { look(networks, device); }
            @Override public void removed(Networks networks, long device) { forget(networks, device); }
        };
        Hooks.SERVER_TICK.add(server -> { if (server.getTickCounter() % LOOK == 0) settle(server); });
        // Distance and dimensions of entangled links are settings.
        Hooks.SERVER_CONFIG_RELOADED.add(server -> CommsData.of(server).version++);
    }

    // ------------------------------------------------------------------ what is seen
    private static void look(Networks n, NetDevice d) {
        if (d.role() == Role.END && !(d instanceof Computer)) return;
        CommsData data = CommsData.of(n.server());
        if (d.on()) better(data, new Doubt(Kind.POWER, d.id()), data.on.add(d.id()));
        else if (data.on.contains(d.id())) worse(n, data, new Doubt(Kind.POWER, d.id()), d instanceof Computer c && (!c.switched() || !c.stats().on()));
    }

    /** A radio card serves this dish. */
    public static void served(Networks n, long dish, Served by) {
        CommsData data = CommsData.of(n.server());
        better(data, new Doubt(Kind.RADIO, dish), !by.equals(data.dishes.put(dish, by)));
    }
    /** No radio card serves this dish. {@code meant} if a player saw to that. */
    public static void unserved(Networks n, long dish, boolean meant) {
        CommsData data = CommsData.of(n.server());
        if (data.dishes.containsKey(dish)) worse(n, data, new Doubt(Kind.RADIO, dish), meant);
    }
    /** Whether the network of an entangled link has qubits. */
    public static void qubits(Networks n, long link, boolean has) {
        CommsData data = CommsData.of(n.server());
        if (has) better(data, new Doubt(Kind.QUBITS, link), data.qubits.add(link));
        else if (data.qubits.contains(link)) worse(n, data, new Doubt(Kind.QUBITS, link), false);
    }

    private static void better(CommsData data, Doubt was, boolean news) {
        data.doubts.remove(was);
        if (news) data.changed();
    }
    private static void worse(Networks n, CommsData data, Doubt what, boolean meant) {
        if (meant) lose(data, what);
        else data.doubts.putIfAbsent(what, n.now());
    }
    private static void lose(CommsData data, Doubt what) {
        data.doubts.remove(what);
        switch (what.kind()) {
            case POWER -> data.on.remove(what.device());
            case RADIO -> data.dishes.remove(what.device());
            case QUBITS -> data.qubits.remove(what.device());
        }
        data.changed();
    }
    private static void forget(Networks n, long device) {
        CommsData data = CommsData.of(n.server());
        for (Kind k : Kind.values()) data.doubts.remove(new Doubt(k, device));
        if (data.on.remove(device) | data.dishes.remove(device) != null | data.qubits.remove(device)) data.changed();
        CommsData.MessageLink link = data.link(device);
        if (link != null) data.remove(link);
        data.removeRequests(r -> r.from() == device || r.to() == device);
    }

    private static void settle(MinecraftServer server) {
        CommsData data = CommsData.of(server);
        if (data.doubts.isEmpty()) return;
        Networks n = Networks.of(server);
        Map<Long, Boolean> whole = new HashMap<>();
        for (var e : List.copyOf(data.doubts.entrySet())) {
            Doubt what = e.getKey();
            // It has unloaded, so what was last seen of it stays.
            if (n.device(what.device()) == null) data.doubts.remove(what);
            else if (n.now() - e.getValue() >= LASTS && whole(n, what.device(), whole)) lose(data, what);
        }
    }

    /** Whether every device that data or power cables lead to from here is loaded. */
    private static boolean whole(Networks n, long from, Map<Long, Boolean> known) {
        Boolean had = known.get(from);
        if (had != null) return had;
        Map<Long, Boolean> seen = new HashMap<>(Map.of(from, true));
        Deque<Long> next = new ArrayDeque<>(List.of(from));
        boolean all = true;
        while (!next.isEmpty()) {
            long id = next.remove();
            all &= n.device(id) != null;
            for (Run r : n.graph().runsOf(id)) {
                for (PortRef p : List.of(r.a(), r.b())) if (seen.put(p.device(), true) == null) next.add(p.device());
                for (long tap : r.taps()) if (seen.put(tap, true) == null) next.add(tap);
            }
        }
        for (long id : seen.keySet()) known.put(id, all);
        return all;
    }

    // ------------------------------------------------------------------ the way
    /** Whether a device was on when it was last seen. */
    public static boolean on(Networks n, long device) { return CommsData.of(n.server()).on.contains(device); }

    record Seen(long comms, long far, long layout) {}

    /** The joins of dishes and links as they are now. Answers that rest on older ones are thrown away. */
    private static Joins joins(Networks n, CommsData data) {
        Seen now = new Seen(data.version, Joins.version(n.server()), n.graph().layout());
        if (!now.equals(data.seen)) {
            data.seen = now;
            data.joins = Joins.of(n, data);
            data.routes.clear();
        }
        return data.joins;
    }

    /** Whether two devices that are joined by dishes or entangled links can pass messages to each other. */
    public static boolean joined(Networks n, long a, long b) { return joins(n, CommsData.of(n.server())).open().getOrDefault(a, List.of()).contains(b); }

    /** Why no message gets from one computer to another, or null if one does. */
    public static @Nullable Refusal route(Networks n, long from, long to) {
        CommsData data = CommsData.of(n.server());
        Joins joins = joins(n, data);
        CommsData.Route asked = new CommsData.Route(from, to);
        if (data.routes.containsKey(asked)) return data.routes.get(asked);
        Refusal answer = search(n, data, joins, from, to);
        if (data.routes.size() >= ROUTES) data.routes.clear();
        data.routes.put(asked, answer);
        return answer;
    }
    private static @Nullable Refusal search(Networks n, CommsData data, Joins joins, long from, long to) {
        if (Reach.find(n.graph(), from, to, view(joins, joins.open(), data.on::contains))) return null;
        Networks.Entry a = n.entry(from), b = n.entry(to);
        // Between dimensions, a player who has no quantum link at all should hear so, and one whose link is down should not.
        boolean apart = a != null && b != null && !a.pos().dimension().equals(b.pos().dimension());
        return apart && !Reach.find(n.graph(), from, to, view(joins, joins.all(), id -> true)) ? Refusal.NEEDS_QUANTUM : Refusal.NO_ROUTE;
    }
    private static Reach.View view(Joins joins, Map<Long, List<Long>> which, LongPredicate up) {
        return new Reach.View() {
            @Override public boolean up(long device) { return up.test(device); }
            @Override public boolean bridge(int id) { return !joins.bridges().contains(id); }
            @Override public Collection<Long> joined(long device) { return which.getOrDefault(device, List.of()); }
        };
    }
}
