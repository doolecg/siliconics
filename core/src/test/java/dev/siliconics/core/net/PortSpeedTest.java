package dev.siliconics.core.net;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.siliconics.core.CableType;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PortSpeedTest {
    private static NetGraph graph(Map<PortRef, Double> ports) {
        var graph = new NetGraph();
        graph.limitPorts(p -> ports.getOrDefault(p, Double.POSITIVE_INFINITY));
        graph.addDevice(new Device(1, Role.END, 1));
        graph.addDevice(new Device(2, Role.SWITCH, 2));
        graph.addRun(new Run(5, new PortRef(1, 0), new PortRef(2, 0), CableType.CAT6A, 1, List.of()));
        return graph;
    }

    @Test void slowPortLimitsFastCable() {
        var graph = graph(Map.of(new PortRef(1, 0), 1.0, new PortRef(2, 0), 10.0));
        assertEquals(1, graph.path(1, 2).orElseThrow().gb());
        assertEquals(1, graph.linkGb(graph.run(5)));
        assertEquals(1, NetMap.capture(graph, new LinkMeter(), 1, 0).links().getFirst().gb());
    }

    @Test void settingsOfPortsAndRoutersCanBeReadBack() {
        var graph = graph(Map.of());
        graph.addDevice(new Device(3, Role.ROUTER, 2));
        assertEquals(0, graph.portVlan(new PortRef(2, 0)));
        graph.setPortVlan(new PortRef(2, 0), 4);
        graph.setRouterJoins(3, java.util.Set.of(4, 5));
        assertEquals(4, graph.portVlan(new PortRef(2, 0)));
        assertEquals(java.util.Set.of(4, 5), graph.routerJoins(3));
        assertEquals(java.util.Set.of(), graph.routerJoins(99));
    }

    @Test void cableLimitsFastPorts() {
        var graph = graph(Map.of(new PortRef(1, 0), 100.0));
        assertEquals(10, graph.path(1, 2).orElseThrow().gb());
    }

    @Test void changedPortSpeedIsSeenAtOnce() {
        var ports = new java.util.HashMap<PortRef, Double>();
        var graph = graph(ports);
        assertEquals(10, graph.path(1, 2).orElseThrow().gb());
        ports.put(new PortRef(2, 0), 1.0);
        graph.changed(2);
        assertEquals(1, graph.path(1, 2).orElseThrow().gb());
    }
}
