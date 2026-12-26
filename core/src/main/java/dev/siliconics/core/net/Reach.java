package dev.siliconics.core.net;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;

/**
 * Whether a message gets from one device to another. It follows the cables, VLANs and routers that items follow, but what is
 * up and what is joined without a cable is for a {@link View} to say, because neither end has to be loaded.
 */
public final class Reach {
    public interface View {
        /** Whether a device on the way passes messages on. Not asked about the two ends. */
        boolean up(long device);
        /** Whether a join in the graph counts. Those that {@link #joined} deals with do not. */
        boolean bridge(int id);
        /** The devices this one is joined to in another way than by the graph. */
        Collection<Long> joined(long device);
    }

    private record State(NetGraph.Node node, int vlan) {}

    private Reach() {}

    public static boolean find(NetGraph graph, long from, long to, View view) {
        var start = graph.node(from);
        var end = graph.node(to);
        if (start == null || end == null) return false;
        if (start == end) return true;
        Set<State> seen = new HashSet<>();
        Queue<State> next = new ArrayDeque<>();
        add(new State(start, start.vlan), seen, next);
        while (!next.isEmpty()) {
            var at = next.remove();
            var node = at.node();
            if (node == end) return true;
            if (node != start && (node.device.role() == Role.END || !view.up(node.device.id()))) continue;
            for (int id : node.runs) {
                var run = graph.run(id);
                if (!run.type().carriesData()) continue;
                int exit = Routing.portVlan(node, run);
                cross(graph, at, exit, run, run.a().device(), seen, next);
                cross(graph, at, exit, run, run.b().device(), seen, next);
                for (long tap : run.taps()) cross(graph, at, exit, run, tap, seen, next);
            }
            for (int id : node.bridges) {
                if (!view.bridge(id)) continue;
                var bridge = graph.bridge(id);
                join(graph, at, bridge.a() == node.device.id() ? bridge.b() : bridge.a(), seen, next);
            }
            for (long other : view.joined(node.device.id())) join(graph, at, other, seen, next);
        }
        return false;
    }

    private static void cross(NetGraph graph, State at, int exit, Run run, long to, Set<State> seen, Queue<State> next) {
        var target = graph.node(to);
        if (target == null || target == at.node()) return;
        Routing.forEachVlan(at.node(), at.vlan(), exit, Routing.portVlan(target, run), target, vlan -> add(new State(target, vlan), seen, next));
    }

    private static void join(NetGraph graph, State at, long to, Set<State> seen, Queue<State> next) {
        var target = graph.node(to);
        if (target != null) Routing.forEachVlan(at.node(), at.vlan(), 0, 0, target, vlan -> add(new State(target, vlan), seen, next));
    }

    private static void add(State state, Set<State> seen, Queue<State> next) {
        if (seen.add(state)) next.add(state);
    }
}
