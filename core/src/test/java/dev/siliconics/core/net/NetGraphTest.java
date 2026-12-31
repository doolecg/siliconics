package dev.siliconics.core.net;

import dev.siliconics.core.CableType;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NetGraphTest {
    private final NetGraph graph = new NetGraph();

    private void devices(int count) {
        for (int i = 1; i <= count; i++) graph.addDevice(new Device(i, Role.SWITCH, count + 2));
    }

    private Run cable(int id, int a, int b, CableType type) {
        return new Run(id, new PortRef(a, b), new PortRef(b, a), type, 1, List.of());
    }

    @Test void runJoinsTwoPorts() {
        devices(2);
        assertTrue(graph.addRun(cable(1, 1, 2, CableType.CAT5E)));
        assertEquals(1, graph.path(1, 2).orElseThrow().gb());
    }

    @Test void cutSplitsNetwork() {
        runJoinsTwoPorts();
        graph.removeRun(1);
        assertEquals(Set.of(1L), graph.networkOf(1));
        assertEquals(Set.of(2L), graph.networkOf(2));
        assertTrue(graph.path(1, 2).isEmpty());
    }

    @Test void portTakesOneRun() {
        runJoinsTwoPorts();
        assertFalse(graph.addRun(cable(2, 1, 2, CableType.CAT6A)));
    }

    @Test void aPathKeepsToItsPort() {
        devices(2);
        graph.addDevice(new Device(3, Role.END, 2));
        graph.addRun(new Run(1, new PortRef(1, 3), new PortRef(3, 0), CableType.CAT5E, 1, List.of()));
        graph.addRun(new Run(2, new PortRef(2, 3), new PortRef(3, 1), CableType.CAT5E, 1, List.of()));
        assertEquals(1, graph.runAt(3, 0));
        assertEquals(0, graph.runAt(3, 5));
        assertTrue(graph.path(3, 0, 1, NetGraph.ANY, 0).isPresent());
        assertTrue(graph.path(3, 1, 1, NetGraph.ANY, 0).isEmpty());
        assertTrue(graph.path(1, NetGraph.ANY, 3, 1, 0).isEmpty());
        assertTrue(graph.path(3, 5, 1, NetGraph.ANY, 0).isEmpty());
        assertTrue(graph.path(3, 1).isPresent());
        assertTrue(graph.path(1, 2).isEmpty(), "an end passes traffic on");
    }

    @Test void tapSharesRun() {
        runJoinsTwoPorts();
        graph.addDevice(new Device(3, Role.END, 0));
        assertTrue(graph.addTap(1, 3));
        assertEquals(Set.of(1L, 2L, 3L), graph.networkOf(3));
        var meter = new LinkMeter();
        meter.use(graph.path(1, 3).orElseThrow(), 16, 0);
        assertEquals(0, meter.allow(graph.path(2, 1).orElseThrow(), 1, 0));
    }

    @Test void fibreLimitHoldsAfterLoading() {
        devices(3);
        assertTrue(graph.addRun(cable(1, 1, 2, CableType.FIBRE)));
        var loaded = NetGraph.fromSnapshot(graph.snapshot());
        loaded.limitFibre(port -> false);
        assertNotNull(loaded.run(1), "a run from before went");
        assertFalse(loaded.addRun(cable(2, 2, 3, CableType.FIBRE)));
    }

    @Test void loopIsSafe() {
        devices(3);
        graph.addRun(cable(1, 1, 2, CableType.CAT5E));
        graph.addRun(cable(2, 2, 3, CableType.CAT5E));
        graph.addRun(cable(3, 3, 1, CableType.CAT5E));
        assertEquals(1, graph.path(1, 3).orElseThrow().hops().size());
    }

    @Test void unrelatedNetworkKeepsCache() {
        runJoinsTwoPorts();
        var path = graph.path(1, 2);
        long version = graph.version(1);
        graph.addDevice(new Device(3, Role.END, 0));
        graph.setUp(3, false);
        assertSame(path, graph.path(1, 2));
        assertEquals(version, graph.version(1));
    }

    @Test void fullLinkSlowsNotDrops() {
        runJoinsTwoPorts();
        var path = graph.path(1, 2).orElseThrow();
        var meter = new LinkMeter();
        assertEquals(16, meter.allow(path, 30, 0));
        meter.use(path, 16, 0);
        assertEquals(1, meter.load(1, 0));
        assertEquals(14, meter.allow(path, 14, 1));
        assertEquals(640, meter.allow(path, 1_000, 100));
    }

    @Test void twoRunsBond() {
        runJoinsTwoPorts();
        graph.addRun(new Run(2, new PortRef(1, 0), new PortRef(2, 0), CableType.CAT6A, 1, List.of()));
        var path = graph.path(1, 2).orElseThrow();
        assertEquals(11, path.gb());
        assertEquals(List.of(1, 2), path.hops().getFirst().runs());
        var meter = new LinkMeter();
        meter.use(path, 88, 0);
        assertEquals(0.5, meter.load(1, 0));
        assertEquals(0.5, meter.load(2, 0));
    }

    @Test void cutUsesSparePath() {
        devices(3);
        graph.addRun(cable(1, 1, 2, CableType.CAT6A));
        graph.addRun(cable(2, 2, 3, CableType.CAT6A));
        graph.addRun(cable(3, 1, 3, CableType.CAT5E));
        assertEquals(10, graph.path(1, 3).orElseThrow().gb());
        graph.removeRun(2);
        assertEquals(1, graph.path(1, 3).orElseThrow().gb());
    }

    @Test void vlansStaySeparate() {
        runJoinsTwoPorts();
        graph.setPortVlan(new PortRef(1, 2), 1);
        graph.setDeviceVlan(2, 2);
        assertTrue(graph.path(1, 2).isEmpty());
        assertEquals(Set.of(1L, 2L), graph.networkOf(1));
    }

    @Test void routerJoinsVlans() {
        devices(2);
        graph.addDevice(new Device(3, Role.ROUTER, 3));
        graph.addRun(cable(1, 1, 3, CableType.CAT5E));
        graph.addRun(cable(2, 2, 3, CableType.CAT5E));
        graph.setDeviceVlan(1, 1);
        graph.setDeviceVlan(2, 2);
        graph.setRouterJoins(3, Set.of(1, 2));
        assertTrue(graph.path(1, 2).isPresent());
        graph.setRouterJoins(3, Set.of(1));
        assertTrue(graph.path(1, 2).isEmpty());
    }

    @Test void downDeviceBlocksPath() {
        runJoinsTwoPorts();
        graph.setUp(2, false);
        assertTrue(graph.path(1, 2).isEmpty());
        assertEquals(Set.of(1L, 2L), graph.networkOf(1));
    }

    @Test void bridgeJoinsNetworks() {
        devices(2);
        assertTrue(graph.addBridge(1, 1, 2, 0.5));
        assertEquals(0.5, graph.path(1, 2).orElseThrow().gb());
        graph.setBridgeSpeed(1, 0);
        assertTrue(graph.path(1, 2).isEmpty());
        assertEquals(Set.of(1L, 2L), graph.networkOf(1));
        graph.removeBridge(1);
        assertEquals(Set.of(1L), graph.networkOf(1));
    }

    @Test void snapshotRoundTrip() {
        devices(4);
        graph.addRun(cable(1, 1, 2, CableType.CAT5E));
        graph.addTap(1, 3);
        graph.addBridge(2, 2, 4, 5);
        graph.setPortVlan(new PortRef(1, 2), 1);
        graph.setDeviceVlan(3, 2);
        graph.setUp(4, false);
        var restored = NetGraph.fromSnapshot(graph.snapshot());
        assertEquals(graph.snapshot(), restored.snapshot());
        assertEquals(graph.networkOf(1), restored.networkOf(1));
        assertEquals(graph.path(1, 2), restored.path(1, 2));
        assertTrue(restored.path(1, 3).isEmpty());
        assertTrue(restored.path(1, 4).isEmpty());
    }

    @Test void randomEditsAgreeWithReference() {
        int count = 12;
        devices(count);
        var rng = new Random(723);
        var runs = new HashMap<Integer, Run>();
        var down = new HashSet<Long>();
        for (int edit = 0; edit < 4_000; edit++) {
            int a = rng.nextInt(1, count + 1);
            int b = rng.nextInt(1, count + 1);
            int id = Math.min(a, b) * count + Math.max(a, b);
            if (rng.nextInt(4) == 0) {
                if (!down.add((long) a)) down.remove((long) a);
                graph.setUp(a, !down.contains((long) a));
            } else if (a != b && runs.containsKey(id)) {
                runs.remove(id);
                assertTrue(graph.removeRun(id));
            } else if (a != b) {
                var run = cable(id, a, b, rng.nextBoolean() ? CableType.CAT5E : CableType.POWER);
                runs.put(id, run);
                assertTrue(graph.addRun(run));
            }

            var physical = reachable(a, runs.values(), Set.of());
            var live = reachable(a, runs.values(), down);
            assertEquals(physical, graph.networkOf(a), "edit " + edit);
            for (long to = 1; to <= count; to++) {
                assertEquals(live.contains(to), graph.path(a, to).isPresent(), "edit " + edit);
            }
        }
    }

    private Set<Long> reachable(long start, Collection<Run> runs, Set<Long> down) {
        var reached = new HashSet<Long>();
        if (down.contains(start)) return reached;
        reached.add(start);
        int size;
        do {
            size = reached.size();
            for (var run : runs) {
                long a = run.a().device();
                long b = run.b().device();
                if (!run.type().carriesData() || down.contains(a) || down.contains(b)) continue;
                if (reached.contains(a) || reached.contains(b)) {
                    reached.add(a);
                    reached.add(b);
                }
            }
        } while (size != reached.size());
        return reached;
    }

    /** The list is kept between calls, so whatever changes a cable or a tap has to show in it. */
    @Test void cablesOfADeviceFollowEveryChange() {
        var random = new java.util.Random(7);
        var graph = new NetGraph();
        for (int id = 1; id <= 12; id++) graph.addDevice(new Device(id, Role.SWITCH, 4));
        int next = 1;
        for (int step = 0; step < 4_000; step++) {
            long a = 1 + random.nextInt(12), b = 1 + random.nextInt(12);
            switch (random.nextInt(7)) {
                case 0, 1, 2 -> graph.addRun(new Run(next++, new PortRef(a, random.nextInt(4)), new PortRef(b, random.nextInt(4)), CableType.CAT5E, 1, List.of()));
                case 3 -> graph.addTap(Math.max(1, next - 1 - random.nextInt(20)), a);
                case 4 -> graph.removeTap(a);
                case 5 -> graph.removeRun(Math.max(1, next - 1 - random.nextInt(20)));
                default -> {
                    if (random.nextInt(10) > 0) break;
                    graph.removeDevice(a);
                    graph.addDevice(new Device(a, Role.SWITCH, 4));
                }
            }
            for (long id = 1; id <= 12; id++) {
                long device = id;
                var there = graph.snapshot().runs().stream().filter(r -> r.a().device() == device || r.b().device() == device || r.taps().contains(device))
                        .sorted(java.util.Comparator.comparingInt(Run::id)).toList();
                assertEquals(there, List.copyOf(graph.runsOf(id)), "step " + step);
            }
        }
    }
}
