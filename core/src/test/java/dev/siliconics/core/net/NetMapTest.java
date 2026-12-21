package dev.siliconics.core.net;

import dev.siliconics.core.CableType;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NetMapTest {
    @Test void showsCableTesterAndStablePositions() {
        var graph = new NetGraph();
        graph.addDevice(new Device(45, Role.SWITCH, 2));
        graph.addDevice(new Device(18, Role.SWITCH, 2));
        graph.addDevice(new Device(90, Role.END, 1));
        graph.addRun(new Run(8, new PortRef(45, 0), new PortRef(18, 0), CableType.CAT5E, 1, List.of()));
        graph.addRun(new Run(9, new PortRef(45, 1), new PortRef(90, 0), CableType.CAT6A, 1, List.of()));
        var meter = new LinkMeter();
        var path = graph.path(18, 90).orElseThrow();
        meter.use(path, 8, 0);
        var map = NetMap.capture(graph, meter, 45, 0);
        assertEquals(List.of(18L, 45L, 90L), map.devices().stream().map(point -> point.device().id()).toList());
        assertEquals(0.5, map.links().getFirst().load());
        var reading = NetMap.testCable(graph, meter, 9, path, 0).orElseThrow();
        assertEquals(10, reading.link().gb());
        assertEquals(List.of(8), reading.slowestHop().orElseThrow().runs());
        graph.setUp(45, false);
        assertEquals(map.devices().stream().map(NetMap.Node::position).toList(),
                NetMap.capture(graph, meter, 45, 1).devices().stream().map(NetMap.Node::position).toList());
    }

    @Test void buildsAndRoutesFiveThousandDevices() {
        var graph = new NetGraph();
        int count = 5_000;
        for (int i = 1; i <= count; i++) graph.addDevice(new Device(i, Role.SWITCH, 4));
        for (int i = 1; i <= count; i++) {
            int next = i % count + 1;
            assertTrue(graph.addRun(new Run(i, new PortRef(i, 0), new PortRef(next, 1), CableType.CAT5E, 1, List.of())));
            assertTrue(graph.addRun(new Run(i + count, new PortRef(i, 2), new PortRef(next, 3),
                    CableType.CAT5E, 1, List.of())));
        }
        assertEquals(count, graph.networkOf(1).size());
        var path = graph.path(1, 2_501);
        assertEquals(2, path.orElseThrow().gb());
        assertEquals(2_500, path.orElseThrow().hops().size());
        assertEquals(2, path.orElseThrow().hops().getFirst().to());
        assertSame(path, graph.path(1, 2_501));
    }
}
