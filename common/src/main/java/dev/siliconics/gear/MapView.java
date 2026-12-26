package dev.siliconics.gear;

import dev.siliconics.computer.OsDrives;
import dev.siliconics.core.net.NetGraph;
import dev.siliconics.core.net.NetMap;
import dev.siliconics.core.net.PortRef;
import dev.siliconics.core.net.Role;
import dev.siliconics.core.net.Run;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.network.RegistryFriendlyByteBuf;

/** What the network map shows: names, shapes and links, and which of them need attention. */
public record MapView(List<Node> nodes, List<Link> links) {
    public static final MapView EMPTY = new MapView(List.of(), List.of());

    public enum Status { OK, OFF, FAULT }
    /** @param fault translation key of what is broken, or empty */
    public record Node(long id, String kind, String name, Role role, Status status, String fault, String address) {}
    public record Key(int run, boolean bridge, long a, long b) {}
    /**
     * @param load percentage of the speed in use
     * @param history percentage of the speed used in each recent step, oldest first
     * @param hint what would speed up a slow link: "cat6a", "fibre", "port", "bond" or empty
     * @param at   for the hint "port", the id of the device whose port is the slower one
     */
    public record Link(Key key, double gb, int load, List<Integer> history, boolean slow, String hint, long at) {
        public Link { history = List.copyOf(history); }
        public long a() { return key.a(); }
        public long b() { return key.b(); }
    }
    public record Changes(List<Node> nodes, List<Link> links, List<Long> gone, List<Key> goneLinks) {
        public boolean isEmpty() { return nodes.isEmpty() && links.isEmpty() && gone.isEmpty() && goneLinks.isEmpty(); }
    }

    /** The network of a device as it is now. */
    public static MapView of(Networks networks, long anchor) {
        NetGraph graph = networks.graph();
        NetMap map = NetMap.capture(graph, networks.meter(), anchor, networks.now());
        List<Node> nodes = new ArrayList<>();
        for (NetMap.Node n : map.devices()) {
            long id = n.device().id();
            Networks.Entry entry = networks.entry(id);
            NetDevice d = networks.device(id);
            String fault = d == null || d.fault() == null ? "" : d.fault();
            Status status = !fault.isEmpty() ? Status.FAULT : d == null || !n.up() ? Status.OFF : Status.OK;
            nodes.add(new Node(id, entry == null ? "" : entry.kind(), entry == null ? "" : entry.name(), n.device().role(), status, fault, OsDrives.address(networks, id)));
        }
        List<Link> raw = new ArrayList<>();
        for (NetMap.Link l : map.links()) {
            int load = percent(l.load());
            List<Integer> history = l.history().stream().map(MapView::percent).toList();
            raw.add(new Link(new Key(l.id(), l.bridge(), l.a(), l.b()), l.gb(), load, history, false, "", 0));
            for (long tap : l.taps()) raw.add(new Link(new Key(l.id(), l.bridge(), l.a(), tap), l.gb(), load, history, false, "", 0));
        }
        Map<Long, List<Link>> at = new HashMap<>();
        for (Link l : raw) for (long end : new long[] {l.a(), l.b()}) at.computeIfAbsent(end, k -> new ArrayList<>()).add(l);
        List<Link> links = new ArrayList<>();
        for (Link l : raw) {
            boolean busy = l.load() >= Gear.BUSY_SHARE.get() * 100;
            // Slower than what lies on both sides of it, so it holds back everything behind it.
            boolean narrow = fastestBeside(at.get(l.a()), l) > l.gb() && fastestBeside(at.get(l.b()), l) > l.gb();
            links.add(busy || narrow ? marked(networks, l) : l);
        }
        return new MapView(List.copyOf(nodes), List.copyOf(links));
    }

    // Steps of five, so a screen is sent a link again only when its reading moves by a visible amount.
    private static int percent(double share) { return (int) Math.round(share * 20) * 5; }

    private static double fastestBeside(List<Link> at, Link self) {
        double best = 0;
        for (Link other : at) if (other.key().run() != self.key().run() || other.key().bridge() != self.key().bridge()) best = Math.max(best, other.gb());
        return best;
    }

    private static Link marked(Networks networks, Link l) {
        Run run = l.key().bridge() ? null : networks.graph().run(l.key().run());
        if (run == null) return new Link(l.key(), l.gb(), l.load(), l.history(), true, "", 0);
        double cable = run.type().gb, a = portGb(networks, run.a()), b = portGb(networks, run.b()), ports = Math.min(a, b);
        String hint = cable < ports ? cable < 10 ? "cat6a" : "fibre" : ports < cable ? "port" : "bond";
        long at = ports < cable ? (a <= b ? run.a() : run.b()).device() : 0;
        return new Link(l.key(), l.gb(), l.load(), l.history(), true, hint, at);
    }

    private static double portGb(Networks networks, PortRef p) {
        NetDevice d = networks.device(p.device());
        return d == null ? Double.POSITIVE_INFINITY : d.portGb(p.port());
    }

    /** What a screen that shows {@code old} has to change to show this. */
    public Changes changesFrom(MapView old) {
        Map<Long, Node> before = new HashMap<>();
        for (Node n : old.nodes) before.put(n.id(), n);
        Map<Key, Link> linksBefore = new HashMap<>();
        for (Link l : old.links) linksBefore.put(l.key(), l);
        List<Node> changed = new ArrayList<>();
        Set<Long> here = new HashSet<>();
        for (Node n : nodes) { here.add(n.id()); if (!n.equals(before.get(n.id()))) changed.add(n); }
        List<Link> changedLinks = new ArrayList<>();
        Set<Key> linksHere = new HashSet<>();
        for (Link l : links) { linksHere.add(l.key()); if (!l.equals(linksBefore.get(l.key()))) changedLinks.add(l); }
        return new Changes(changed, changedLinks, before.keySet().stream().filter(id -> !here.contains(id)).toList(),
                linksBefore.keySet().stream().filter(k -> !linksHere.contains(k)).toList());
    }

    static void write(RegistryFriendlyByteBuf buf, Changes changes) {
        buf.writeVarInt(changes.nodes().size());
        for (Node n : changes.nodes()) {
            buf.writeVarLong(n.id());
            buf.writeUtf(n.kind());
            buf.writeUtf(n.name());
            buf.writeEnum(n.role());
            buf.writeEnum(n.status());
            buf.writeUtf(n.fault());
            buf.writeUtf(n.address());
        }
        buf.writeVarInt(changes.links().size());
        for (Link l : changes.links()) {
            write(buf, l.key());
            buf.writeDouble(l.gb());
            buf.writeVarInt(l.load());
            buf.writeVarInt(l.history().size());
            for (int step : l.history()) buf.writeByte(step);
            buf.writeBoolean(l.slow());
            buf.writeUtf(l.hint());
            buf.writeVarLong(l.at());
        }
        buf.writeVarInt(changes.gone().size());
        for (long id : changes.gone()) buf.writeVarLong(id);
        buf.writeVarInt(changes.goneLinks().size());
        for (Key k : changes.goneLinks()) write(buf, k);
    }
    private static void write(RegistryFriendlyByteBuf buf, Key k) {
        buf.writeVarInt(k.run());
        buf.writeBoolean(k.bridge());
        buf.writeVarLong(k.a());
        buf.writeVarLong(k.b());
    }
    private static Key key(RegistryFriendlyByteBuf buf) { return new Key(buf.readVarInt(), buf.readBoolean(), buf.readVarLong(), buf.readVarLong()); }

    static Changes read(RegistryFriendlyByteBuf buf) {
        List<Node> nodes = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) {
            nodes.add(new Node(buf.readVarLong(), buf.readUtf(), buf.readUtf(), buf.readEnum(Role.class), buf.readEnum(Status.class), buf.readUtf(), buf.readUtf()));
        }
        List<Link> links = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) {
            Key key = key(buf);
            double gb = buf.readDouble();
            int load = buf.readVarInt();
            List<Integer> history = new ArrayList<>();
            for (int n = buf.readVarInt(); n > 0; n--) history.add((int) buf.readUnsignedByte());
            links.add(new Link(key, gb, load, history, buf.readBoolean(), buf.readUtf(), buf.readVarLong()));
        }
        List<Long> gone = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) gone.add(buf.readVarLong());
        List<Key> goneLinks = new ArrayList<>();
        for (int i = buf.readVarInt(); i > 0; i--) goneLinks.add(key(buf));
        return new Changes(nodes, links, gone, goneLinks);
    }
}
