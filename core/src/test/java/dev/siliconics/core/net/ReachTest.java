package dev.siliconics.core.net;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.siliconics.core.CableType;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ReachTest {
    private final NetGraph graph = new NetGraph();
    private final Set<Long> down = new HashSet<>();
    private final Set<Integer> judged = new HashSet<>();
    private final Map<Long, List<Long>> joined = new HashMap<>();
    private final Reach.View view = new Reach.View() {
        @Override public boolean up(long device) { return !down.contains(device); }
        @Override public boolean bridge(int id) { return !judged.contains(id); }
        @Override public Collection<Long> joined(long device) { return joined.getOrDefault(device, List.of()); }
    };
    private int runs;

    private void device(long id, Role role) { graph.addDevice(new Device(id, role, 8)); }
    private void cable(long a, long b) { assertTrue(graph.addRun(new Run(++runs, new PortRef(a, graph.freePort(a).orElseThrow()), new PortRef(b, graph.freePort(b).orElseThrow()), CableType.CAT5E, 1, List.of()))); }
    private void join(long a, long b) { joined.put(a, List.of(b)); joined.put(b, List.of(a)); }
    private boolean reaches(long a, long b) { return Reach.find(graph, a, b, view); }

    /** Two computers, 1 and 4, each with a dish, 2 and 3. */
    private void bases() {
        for (long id : new long[] {1, 4}) device(id, Role.END);
        for (long id : new long[] {2, 3}) device(id, Role.SWITCH);
        cable(1, 2);
        cable(3, 4);
    }

    @Test void needsAChain() {
        bases();
        assertTrue(reaches(1, 1));
        assertTrue(reaches(1, 2));
        assertFalse(reaches(1, 4));
        assertFalse(reaches(1, 99));
        join(2, 3);
        assertTrue(reaches(1, 4));
        assertTrue(reaches(4, 1));
    }

    @Test void aDeviceThatIsOffPassesNothingOn() {
        bases();
        join(2, 3);
        // What the graph says is up does not matter, because nothing has to be loaded.
        for (long id = 1; id <= 4; id++) graph.setUp(id, false);
        assertTrue(reaches(1, 4));
        down.add(3L);
        assertFalse(reaches(1, 4));
        down.clear();
        // Whether the ends are on is for the caller to say.
        down.addAll(List.of(1L, 4L));
        assertTrue(reaches(1, 4));
    }

    @Test void aComputerPassesNothingOn() {
        for (long id = 1; id <= 3; id++) device(id, Role.END);
        cable(1, 2);
        cable(2, 3);
        assertTrue(reaches(1, 2));
        assertFalse(reaches(1, 3));
    }

    @Test void onlyJoinsOfTheGraphThatCount() {
        bases();
        graph.addBridge(7, 2, 3, 1);
        assertTrue(reaches(1, 4));
        judged.add(7);
        assertFalse(reaches(1, 4));
    }

    @Test void vlansStayApart() {
        bases();
        join(2, 3);
        graph.setDeviceVlan(1, 1);
        graph.setDeviceVlan(4, 2);
        assertFalse(reaches(1, 4));
        device(5, Role.ROUTER);
        cable(2, 5);
        assertTrue(reaches(1, 4), "a router joins them");
        graph.setRouterJoins(5, Set.of(1, 3));
        assertFalse(reaches(1, 4), "this router does not");
    }

    @Test void tapsAreOnTheCable() {
        bases();
        device(6, Role.END);
        assertTrue(graph.addTap(1, 6));
        assertTrue(reaches(6, 2));
        join(2, 3);
        assertTrue(reaches(6, 4));
    }

    @Test void layoutChangesOnlyWithTheCabling() {
        bases();
        long before = graph.layout();
        graph.setUp(2, false);
        graph.changed(3);
        assertTrue(graph.layout() == before);
        graph.removeRun(1);
        assertTrue(graph.layout() > before);
    }
}
