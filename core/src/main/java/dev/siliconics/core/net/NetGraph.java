package dev.siliconics.core.net;

import dev.siliconics.core.CableType;
import java.util.*;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

/** Mutable graph for the simulation thread. */
public final class NetGraph {
    public record Bridge(int id, long a, long b, double gb) {}
    public record Settings(Device device, boolean up, int vlan, Map<Integer, Integer> portVlans,
                           Set<Integer> routerJoins) {
        public Settings {
            portVlans = Map.copyOf(portVlans);
            routerJoins = Set.copyOf(routerJoins);
        }
    }
    public record Snapshot(List<Settings> devices, List<Run> runs, List<Bridge> bridges) {
        public Snapshot {
            devices = List.copyOf(devices);
            runs = List.copyOf(runs);
            bridges = List.copyOf(bridges);
        }
    }

    /** In place of a port: any way out, or the cable that a tapped device is served from. */
    public static final int ANY = -1, TAP = -2;

    static final class Node {
        Device device;
        boolean up = true;
        int vlan;
        long revision;
        Component component;
        final Map<Integer, Integer> ports = new HashMap<>();
        final Map<Integer, Integer> portVlans = new HashMap<>();
        Set<Integer> joins = Set.of();
        final Set<Integer> runs = new HashSet<>();
        final Set<Integer> bridges = new HashSet<>();
        /** The runs in order, as of a {@link #layout}. */
        List<Run> sorted = List.of();
        long sortedAt = -1;

        Node(Device device) { this.device = device; }
    }
    private record Component(Set<Long> members, long id, long version,
                             Map<Node, Map<Node, Map<Integer, Optional<Path>>>> paths) {}

    private final Map<Integer, Run> runs = new HashMap<>();
    private final Map<Integer, Bridge> bridges = new HashMap<>();
    private final Map<Long, Integer> taps = new HashMap<>();
    private Predicate<PortRef> acceptsFibre;
    private long revision, layout;
    private ToDoubleFunction<PortRef> portGb = port -> Double.POSITIVE_INFINITY;

    public NetGraph() { this(port -> true); }

    public NetGraph(Predicate<PortRef> acceptsFibre) {
        this.acceptsFibre = Objects.requireNonNull(acceptsFibre);
    }

    /** Sets which ports new fibre runs may use. Runs that are already there stay. */
    public void limitFibre(Predicate<PortRef> acceptsFibre) {
        this.acceptsFibre = Objects.requireNonNull(acceptsFibre);
    }

    /** Sets how fast each port can go, in Gb. A run is as fast as the slowest of its cable and its two end ports. */
    public void limitPorts(ToDoubleFunction<PortRef> portGb) {
        this.portGb = Objects.requireNonNull(portGb);
    }

    /** The speed of a run in Gb, after the limits of its end ports. */
    public double linkGb(Run run) {
        return Math.min(run.type().gb, Math.min(portGb.applyAsDouble(run.a()), portGb.applyAsDouble(run.b())));
    }

    /** The VLAN of a port, 0 for any. */
    public int portVlan(PortRef port) {
        var node = node(port.device());
        return node == null ? 0 : node.portVlans.getOrDefault(port.port(), 0);
    }

    /** The VLANs a router was told to join. Empty means all of them. */
    public Set<Integer> routerJoins(long id) {
        var node = node(id);
        return node == null ? Set.of() : node.joins;
    }

    /** Forgets the cached routes through a device, for instance after the speed of one of its ports changed. */
    public void changed(long id) {
        var node = node(id);
        if (node != null) stale(node);
    }

    /** Counts up whenever cables, joins or VLANs change, but not when a device goes on or off or a speed changes. */
    public long layout() { return layout; }

    // A reusable lookup key avoids boxing ids on the cached path.
    private final Map<DeviceKey, Node> nodes = new HashMap<>();
    private static final class DeviceKey {
        long id;
        DeviceKey(long id) { this.id = id; }
        @Override public int hashCode() { return Long.hashCode(id); }
        @Override public boolean equals(Object value) {
            return value instanceof DeviceKey other && id == other.id;
        }
    }
    private final DeviceKey probe = new DeviceKey(0);

    Node node(long id) {
        probe.id = id;
        return nodes.get(probe);
    }

    private Node requireNode(long id) {
        var node = node(id);
        if (node == null) throw new IllegalArgumentException("Unknown device " + id);
        return node;
    }

    public void addDevice(Device device) {
        if (device.ports() < 0 || node(device.id()) != null) {
            throw new IllegalArgumentException("Invalid device " + device);
        }
        var node = new Node(device);
        nodes.put(new DeviceKey(device.id()), node);
        touch(node);
    }

    public Device device(long id) {
        var node = node(id);
        return node == null ? null : node.device;
    }

    public List<Run> removeDevice(long id) {
        var node = node(id);
        if (node == null) return List.of();
        var removed = new ArrayList<Run>();
        for (var run : runsOf(id)) {
            if (run.a().device() == id || run.b().device() == id) {
                removed.add(run);
                removeRun(run.id());
            }
        }
        removeTap(id);
        for (int bridge : List.copyOf(node.bridges)) removeBridge(bridge);
        probe.id = id;
        nodes.remove(probe);
        layout++;
        return List.copyOf(removed);
    }

    public void resize(long id, int ports) {
        var node = requireNode(id);
        if (ports < 0) throw new IllegalArgumentException("Negative port count");
        if (ports == node.device.ports()) return;
        for (int port : List.copyOf(node.ports.keySet())) {
            if (port >= ports) removeRun(node.ports.get(port));
        }
        node.portVlans.keySet().removeIf(port -> port >= ports);
        node.device = new Device(id, node.device.role(), ports);
        touch(node);
    }

    private boolean valid(PortRef port) {
        var node = node(port.device());
        return node != null && port.port() >= 0 && port.port() < node.device.ports();
    }

    private boolean available(PortRef port) {
        return valid(port) && !node(port.device()).ports.containsKey(port.port());
    }

    public boolean addRun(Run run) {
        var a = run.a();
        var b = run.b();
        if (runs.containsKey(run.id()) || a.device() == b.device() || !available(a) || !available(b)
                || run.length() > run.type().maxLength
                || run.type() == CableType.FIBRE && (!acceptsFibre.test(a) || !acceptsFibre.test(b))) return false;
        var unique = new HashSet<Long>();
        for (long tap : run.taps()) {
            if (node(tap) == null || tap == a.device() || tap == b.device()
                    || taps.containsKey(tap) || !unique.add(tap)) return false;
        }
        runs.put(run.id(), run);
        for (var port : List.of(a, b)) {
            var node = node(port.device());
            node.ports.put(port.port(), run.id());
            node.runs.add(run.id());
            touch(node);
        }
        for (long tap : run.taps()) attachTap(run.id(), tap);
        return true;
    }

    public boolean removeRun(int id) {
        var run = runs.remove(id);
        if (run == null) return false;
        for (var port : List.of(run.a(), run.b())) {
            var node = node(port.device());
            node.ports.remove(port.port());
            node.runs.remove(id);
            touch(node);
        }
        for (long tap : run.taps()) {
            taps.remove(tap);
            var node = node(tap);
            node.runs.remove(id);
            touch(node);
        }
        return true;
    }

    public Run run(int id) { return runs.get(id); }

    public Collection<Run> runsOf(long id) {
        var node = node(id);
        if (node == null) return List.of();
        // Power is planned twice a second and asks this of every device.
        if (node.sortedAt != layout) {
            node.sorted = node.runs.stream().sorted().map(runs::get).toList();
            node.sortedAt = layout;
        }
        return node.sorted;
    }

    public OptionalInt freePort(long id) {
        var node = node(id);
        if (node != null) {
            for (int port = 0; port < node.device.ports(); port++) {
                if (!node.ports.containsKey(port)) return OptionalInt.of(port);
            }
        }
        return OptionalInt.empty();
    }

    private void attachTap(int run, long id) {
        taps.put(id, run);
        var node = node(id);
        node.runs.add(run);
        touch(node);
    }

    public boolean addTap(int id, long device) {
        var run = runs.get(id);
        if (run == null || node(device) == null || taps.containsKey(device)
                || run.a().device() == device || run.b().device() == device) return false;
        var members = new ArrayList<>(run.taps());
        members.add(device);
        runs.put(id, new Run(id, run.a(), run.b(), run.type(), run.length(), members));
        attachTap(id, device);
        touch(node(run.a().device()));
        return true;
    }

    public void removeTap(long device) {
        var id = taps.remove(device);
        if (id == null) return;
        var run = runs.get(id);
        var members = new ArrayList<>(run.taps());
        members.remove(Long.valueOf(device));
        runs.put(id, new Run(id, run.a(), run.b(), run.type(), run.length(), members));
        var node = node(device);
        node.runs.remove(id);
        touch(node);
        touch(node(run.a().device()));
    }

    /** Installs a bridge at the given speed in Gb, including zero for an inactive bridge. */
    public boolean addBridge(int id, long a, long b, double gb) {
        if (a == b || node(a) == null || node(b) == null || bridges.containsKey(id)
                || !Double.isFinite(gb) || gb < 0) return false;
        bridges.put(id, new Bridge(id, a, b, gb));
        for (long device : new long[] {a, b}) {
            var node = node(device);
            node.bridges.add(id);
            touch(node);
        }
        return true;
    }

    public void removeBridge(int id) {
        var bridge = bridges.remove(id);
        if (bridge == null) return;
        for (long device : new long[] {bridge.a(), bridge.b()}) {
            var node = node(device);
            node.bridges.remove(id);
            touch(node);
        }
    }

    /** Sets bridge speed in Gb. */
    public void setBridgeSpeed(int id, double gb) {
        if (!Double.isFinite(gb) || gb < 0) throw new IllegalArgumentException("Invalid bridge speed " + gb);
        var bridge = bridges.get(id);
        if (bridge == null || bridge.gb() == gb) return;
        bridges.put(id, new Bridge(id, bridge.a(), bridge.b(), gb));
        stale(node(bridge.a()));
    }

    /** The bridge with this id, or null. */
    public Bridge bridge(int id) { return bridges.get(id); }

    public void setUp(long id, boolean up) {
        var node = requireNode(id);
        if (node.up == up) return;
        node.up = up;
        stale(node);
    }

    private static void checkVlan(int vlan) {
        if (vlan < 0 || vlan > 16) throw new IllegalArgumentException("Invalid VLAN " + vlan);
    }

    public void setPortVlan(PortRef port, int vlan) {
        checkVlan(vlan);
        if (!valid(port)) throw new IllegalArgumentException("Unknown port " + port);
        var node = node(port.device());
        if (node.portVlans.getOrDefault(port.port(), 0) == vlan) return;
        if (vlan == 0) node.portVlans.remove(port.port());
        else node.portVlans.put(port.port(), vlan);
        touch(node);
    }

    public void setDeviceVlan(long id, int vlan) {
        checkVlan(vlan);
        var node = requireNode(id);
        if (node.vlan == vlan) return;
        node.vlan = vlan;
        touch(node);
    }

    public void setRouterJoins(long id, Set<Integer> vlans) {
        var node = requireNode(id);
        if (node.device.role() != Role.ROUTER || vlans.contains(0)) {
            throw new IllegalArgumentException("Expected router and numbered VLANs");
        }
        vlans.forEach(NetGraph::checkVlan);
        if (node.joins.equals(vlans)) return;
        node.joins = Set.copyOf(vlans);
        touch(node);
    }

    private void touch(Node node) {
        layout++;
        stale(node);
    }

    private void stale(Node node) {
        long stamp = ++revision;
        node.revision = stamp;
        if (node.component == null) return;
        for (long id : node.component.members()) {
            var member = node(id);
            member.component = null;
            member.revision = stamp;
        }
    }

    private Component component(Node start) {
        if (start.component != null) return start.component;
        var members = new HashSet<Long>();
        var visitedRuns = new HashSet<Integer>();
        var pending = new ArrayDeque<Long>();
        long id = start.device.id();
        long version = 0;
        enqueue(id, members, pending);
        while (!pending.isEmpty()) {
            long next = pending.remove();
            var node = node(next);
            id = Math.min(id, next);
            version = Math.max(version, node.revision);
            for (int runId : node.runs) {
                var run = runs.get(runId);
                if (!run.type().carriesData() || !visitedRuns.add(runId)) continue;
                enqueue(run.a().device(), members, pending);
                enqueue(run.b().device(), members, pending);
                for (long tap : run.taps()) enqueue(tap, members, pending);
            }
            for (int bridgeId : node.bridges) {
                var bridge = bridges.get(bridgeId);
                enqueue(bridge.a() == next ? bridge.b() : bridge.a(), members, pending);
            }
        }
        var component = new Component(Set.copyOf(members), id, version, new HashMap<>());
        for (long member : members) node(member).component = component;
        return component;
    }

    private static void enqueue(long id, Set<Long> members, Queue<Long> pending) {
        if (members.add(id)) pending.add(id);
    }

    public Set<Long> networkOf(long id) {
        var node = node(id);
        return node == null ? Set.of() : component(node).members();
    }

    public long networkId(long id) {
        var node = node(id);
        return node == null ? id : component(node).id();
    }

    public long version(long id) {
        var node = node(id);
        return node == null ? 0 : component(node).version();
    }

    public Optional<Path> path(long from, long to) { return path(from, to, 0); }

    public Optional<Path> path(long from, long to, int vlan) { return path(from, ANY, to, ANY, vlan); }

    /** The run at a port, or 0 if nothing is plugged in there. {@link #TAP} names the run the device is tapped into. */
    public int runAt(long id, int port) {
        var node = node(id);
        if (node == null) return 0;
        return port == TAP ? taps.getOrDefault(id, 0) : node.ports.getOrDefault(port, 0);
    }

    /** The best route that leaves by one port and arrives at another. {@link #ANY} leaves the choice open. */
    public Optional<Path> path(long from, int fromPort, long to, int toPort, int vlan) {
        checkVlan(vlan);
        var start = node(from);
        var end = node(to);
        if (start == null || end == null || !start.up || !end.up || component(start) != component(end)) {
            return Optional.empty();
        }
        var paths = start.component.paths().get(start);
        if (paths == null) {
            paths = new HashMap<>();
            start.component.paths().put(start, paths);
        }
        var byVlan = paths.get(end);
        if (byVlan == null) {
            byVlan = new HashMap<>();
            paths.put(end, byVlan);
        }
        int key = vlan + 32 * (2 + fromPort == 1 ? 0 : 3 + fromPort) + 32 * 1024 * (2 + toPort == 1 ? 0 : 3 + toPort);
        var cached = byVlan.get(key);
        if (cached != null) return cached;
        int out = fromPort == ANY ? 0 : runAt(from, fromPort), in = toPort == ANY ? 0 : runAt(to, toPort);
        Optional<Path> path = fromPort != ANY && out == 0 || toPort != ANY && in == 0 ? Optional.empty() : Routing.find(this, start, end, vlan, out, in);
        byVlan.put(key, path);
        return path;
    }

    public Snapshot snapshot() {
        var settings = nodes.values().stream().sorted(Comparator.comparingLong(n -> n.device.id()))
                .map(n -> new Settings(n.device, n.up, n.vlan, n.portVlans, n.joins)).toList();
        return new Snapshot(settings, runs.values().stream().sorted(Comparator.comparingInt(Run::id)).toList(),
                bridges.values().stream().sorted(Comparator.comparingInt(Bridge::id)).toList());
    }

    public static NetGraph fromSnapshot(Snapshot snapshot) {
        return fromSnapshot(snapshot, port -> true);
    }

    public static NetGraph fromSnapshot(Snapshot snapshot, Predicate<PortRef> acceptsFibre) {
        var graph = new NetGraph(acceptsFibre);
        for (var settings : snapshot.devices()) {
            long id = settings.device().id();
            graph.addDevice(settings.device());
            graph.setUp(id, settings.up());
            graph.setDeviceVlan(id, settings.vlan());
            settings.portVlans().forEach((port, vlan) -> graph.setPortVlan(new PortRef(id, port), vlan));
            if (settings.device().role() == Role.ROUTER) graph.setRouterJoins(id, settings.routerJoins());
        }
        for (var run : snapshot.runs()) {
            if (!graph.addRun(run)) throw new IllegalArgumentException("Invalid saved run " + run.id());
        }
        for (var bridge : snapshot.bridges()) {
            if (!graph.addBridge(bridge.id(), bridge.a(), bridge.b(), bridge.gb())) {
                throw new IllegalArgumentException("Invalid saved bridge " + bridge.id());
            }
        }
        return graph;
    }
}

