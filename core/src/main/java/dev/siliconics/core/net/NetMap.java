package dev.siliconics.core.net;

import dev.siliconics.core.CableType;
import java.util.*;

/** Immutable network map and cable tester readings for the UI. */
public record NetMap(List<Node> devices, List<Link> links) {
    /** Position in map grid cells. */
    public record Position(int x, int y) {}
    public record Node(Device device, boolean up, int vlan, Position position) {}

    /** Speed is in Gb, and load and each step of history are fractions from zero to one. */
    public record Link(int id, boolean bridge, long a, long b, List<Long> taps,
                       CableType type, double gb, double load, List<Double> history) {
        public Link { taps = List.copyOf(taps); history = List.copyOf(history); }
    }
    public record CableReading(Link link, Optional<Hop> slowestHop) {}

    public NetMap {
        devices = List.copyOf(devices);
        links = List.copyOf(links);
    }

    /** Captures the installed data network and its readings at the supplied simulation tick. */
    public static NetMap capture(NetGraph graph, LinkMeter meter, long device, long tick) {
        var members = graph.networkOf(device).stream().sorted().toList();
        int columns = Math.max(1, (int) Math.ceil(Math.sqrt(members.size())));
        var devices = new ArrayList<Node>();
        var cables = new TreeMap<Integer, Link>();
        var bridges = new TreeMap<Integer, Link>();
        for (long id : members) {
            var node = graph.node(id);
            int index = devices.size();
            devices.add(new Node(node.device, node.up, node.vlan, new Position(index % columns, index / columns)));
            for (int runId : node.runs) {
                var run = graph.run(runId);
                if (run.type().carriesData()) cables.computeIfAbsent(runId, ignored -> cable(graph, run, meter, tick));
            }
            for (int bridgeId : node.bridges) {
                bridges.computeIfAbsent(bridgeId, ignored -> bridge(graph.bridge(bridgeId), meter, tick));
            }
        }
        var links = new ArrayList<>(cables.values());
        links.addAll(bridges.values());
        return new NetMap(devices, links);
    }

    /** The links of {@link #capture} with at least this load, without the work of a whole map. */
    public static List<Link> busy(NetGraph graph, LinkMeter meter, long device, long tick, double load) {
        var runs = new TreeSet<Integer>();
        var bridges = new TreeSet<Integer>();
        for (long id : graph.networkOf(device)) {
            var node = graph.node(id);
            runs.addAll(node.runs);
            bridges.addAll(node.bridges);
        }
        var links = new ArrayList<Link>();
        for (int id : runs) {
            if (graph.run(id).type().carriesData() && meter.load(id, tick) >= load) links.add(cable(graph, graph.run(id), meter, tick));
        }
        for (int id : bridges) if (meter.bridgeLoad(id, tick) >= load) links.add(bridge(graph.bridge(id), meter, tick));
        return links;
    }

    /** Returns the first bottleneck hop in travel order. */
    public static Optional<Hop> slowestHop(Path path) {
        return path.hops().stream().min(Comparator.comparingDouble(Hop::gb));
    }

    /** Reads the cable at the supplied simulation tick and reports the selected path's bottleneck. */
    public static Optional<CableReading> testCable(NetGraph graph, LinkMeter meter, int runId, Path path, long tick) {
        var run = graph.run(runId);
        if (run == null) return Optional.empty();
        return Optional.of(new CableReading(cable(graph, run, meter, tick), slowestHop(path)));
    }

    private static Link bridge(NetGraph.Bridge bridge, LinkMeter meter, long tick) {
        return new Link(bridge.id(), true, bridge.a(), bridge.b(), List.of(), null,
                bridge.gb(), meter.bridgeLoad(bridge.id(), tick), meter.bridgeHistory(bridge.id(), tick));
    }

    private static Link cable(NetGraph graph, Run run, LinkMeter meter, long tick) {
        return new Link(run.id(), false, run.a().device(), run.b().device(), run.taps(),
                run.type(), graph.linkGb(run), meter.load(run.id(), tick), meter.history(run.id(), tick));
    }
}
