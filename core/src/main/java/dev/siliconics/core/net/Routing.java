package dev.siliconics.core.net;

import java.util.*;

final class Routing {
    private record State(NetGraph.Node node, int vlan) {}
    private record Step(State state, Hop hop) {}
    private record Arrival(State from, Step step) {}
    private record Candidate(State state, double speed) {}

    private final NetGraph graph;
    private final NetGraph.Node start, end;
    /** The only run the route may leave or arrive by, or 0 for any. */
    private final int out, in;
    private final Map<State, List<Step>> edges = new HashMap<>();

    private Routing(NetGraph graph, NetGraph.Node start, NetGraph.Node end, int out, int in) {
        this.graph = graph;
        this.start = start;
        this.end = end;
        this.out = out;
        this.in = in;
    }

    static Optional<Path> find(NetGraph graph, NetGraph.Node start, NetGraph.Node end, int vlan, int out, int in) {
        int initial = meet(vlan, start.vlan);
        if (initial < 0) return Optional.empty();
        if (start == end) return Optional.of(new Path(List.of(), Double.POSITIVE_INFINITY));
        var routing = new Routing(graph, start, end, out, in);
        var source = new State(start, initial);
        double speed = routing.widest(source, end);
        return speed == 0 ? Optional.empty() : routing.shortest(source, end, speed);
    }

    private double widest(State source, NetGraph.Node end) {
        var pending = new PriorityQueue<Candidate>(Comparator.comparingDouble(Candidate::speed).reversed());
        var best = new HashMap<State, Double>();
        pending.add(new Candidate(source, Double.POSITIVE_INFINITY));
        best.put(source, Double.POSITIVE_INFINITY);
        while (!pending.isEmpty()) {
            var current = pending.remove();
            if (current.speed() < best.get(current.state())) continue;
            if (current.state().node() == end) return current.speed();
            for (var step : edges.computeIfAbsent(current.state(), this::steps)) {
                double speed = Math.min(current.speed(), step.hop().gb());
                if (speed <= best.getOrDefault(step.state(), 0.0)) continue;
                best.put(step.state(), speed);
                pending.add(new Candidate(step.state(), speed));
            }
        }
        return 0;
    }

    // A shorter prefix can win once a later hop limits both routes to the same speed.
    private Optional<Path> shortest(State source, NetGraph.Node end, double speed) {
        var pending = new ArrayDeque<List<State>>();
        var parents = new HashMap<State, Step>();
        pending.add(List.of(source));
        parents.put(source, null);
        while (!pending.isEmpty()) {
            var next = new TreeMap<Hop, List<Arrival>>(Routing::compareHops);
            for (var current : pending.remove()) {
                if (current.node() == end) {
                    var hops = new ArrayList<Hop>();
                    while (!current.equals(source)) {
                        var parent = parents.get(current);
                        hops.add(parent.hop());
                        current = parent.state();
                    }
                    Collections.reverse(hops);
                    return Optional.of(new Path(hops, speed));
                }
                for (var step : edges.computeIfAbsent(current, this::steps)) {
                    if (step.hop().gb() < speed || parents.containsKey(step.state())) continue;
                    next.computeIfAbsent(step.hop(), ignored -> new ArrayList<>()).add(new Arrival(current, step));
                }
            }
            for (var entry : next.entrySet()) {
                var group = new ArrayList<State>();
                for (var arrival : entry.getValue()) {
                    var state = arrival.step().state();
                    if (parents.containsKey(state)) continue;
                    parents.put(state, new Step(arrival.from(), arrival.step().hop()));
                    group.add(state);
                }
                if (!group.isEmpty()) pending.add(group);
            }
        }
        throw new IllegalStateException("Widest route disappeared");
    }

    private List<Step> steps(State state) {
        var source = state.node();
        if (source != start && source.device.role() == Role.END) return List.of();
        var bonds = new HashMap<State, List<Hop.Link>>();
        long from = source.device.id();
        for (int id : source.runs) {
            if (source == start && out != 0 && id != out) continue;
            var run = graph.run(id);
            if (!run.type().carriesData()) continue;
            var link = new Hop.Link(id, false, graph.linkGb(run));
            int exit = portVlan(source, run);
            addCable(state, exit, run, link, run.a().device(), bonds);
            addCable(state, exit, run, link, run.b().device(), bonds);
            for (long tap : run.taps()) addCable(state, exit, run, link, tap, bonds);
        }

        var result = new ArrayList<Step>();
        bonds.forEach((target, links) -> {
            links.sort(Comparator.comparingInt(Hop.Link::id));
            double gb = links.stream().mapToDouble(Hop.Link::gb).sum();
            var ids = links.stream().map(Hop.Link::id).toList();
            result.add(new Step(target, new Hop(ids, gb, from, target.node().device.id(), links)));
        });
        for (int id : source == start && out != 0 ? Set.<Integer>of() : source.bridges) {
            var bridge = graph.bridge(id);
            long to = bridge.a() == from ? bridge.b() : bridge.a();
            var target = graph.node(to);
            if (bridge.gb() == 0 || !target.up || target == end && in != 0) continue;
            var link = new Hop.Link(id, true, bridge.gb());
            var hop = new Hop(List.of(), bridge.gb(), from, to, List.of(link));
            forEachVlan(state, 0, 0, target, vlan -> result.add(new Step(new State(target, vlan), hop)));
        }
        return result;
    }

    private void addCable(State state, int exit, Run run, Hop.Link link, long targetId,
                          Map<State, List<Hop.Link>> bonds) {
        var target = graph.node(targetId);
        if (target == state.node() || !target.up || target == end && in != 0 && run.id() != in) return;
        forEachVlan(state, exit, portVlan(target, run), target, vlan ->
                bonds.computeIfAbsent(new State(target, vlan), ignored -> new ArrayList<>()).add(link));
    }

    private static int compareHops(Hop left, Hop right) {
        int order = Long.compare(left.to(), right.to());
        if (order != 0) return order;
        var a = left.links();
        var b = right.links();
        for (int i = 0; i < Math.min(a.size(), b.size()); i++) {
            order = Integer.compare(a.get(i).id(), b.get(i).id());
            if (order != 0) return order;
            order = Boolean.compare(a.get(i).bridge(), b.get(i).bridge());
            if (order != 0) return order;
        }
        return Integer.compare(a.size(), b.size());
    }

    static int portVlan(NetGraph.Node node, Run run) {
        long id = node.device.id();
        if (id == run.a().device()) return node.portVlans.getOrDefault(run.a().port(), 0);
        if (id == run.b().device()) return node.portVlans.getOrDefault(run.b().port(), 0);
        return 0;
    }

    private static void forEachVlan(State state, int exit, int entry, NetGraph.Node target,
                                    java.util.function.IntConsumer action) {
        forEachVlan(state.node(), state.vlan(), exit, entry, target, action);
    }

    /** The VLANs in which traffic that is at {@code router} in {@code vlan} can arrive at {@code target}. */
    static void forEachVlan(NetGraph.Node router, int vlan, int exit, int entry, NetGraph.Node target,
                            java.util.function.IntConsumer action) {
        int required = meet(meet(exit, entry), target.vlan);
        if (required < 0) return;
        int unchanged = meet(vlan, required);
        if (unchanged >= 0) action.accept(unchanged);
        if (router.device.role() != Role.ROUTER || !joins(router, vlan)) return;
        if (required != 0) {
            if (unchanged < 0 && joins(router, required)) action.accept(required);
        } else {
            for (int to = 1; to <= 16; to++) {
                if (to != unchanged && joins(router, to)) action.accept(to);
            }
        }
    }

    private static boolean joins(NetGraph.Node router, int vlan) {
        return vlan == 0 || router.joins.isEmpty() || router.joins.contains(vlan);
    }

    static int meet(int vlan, int encountered) {
        if (vlan == 0) return encountered;
        return encountered == 0 || encountered == vlan ? vlan : -1;
    }
}

