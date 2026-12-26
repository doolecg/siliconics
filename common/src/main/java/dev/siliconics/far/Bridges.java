package dev.siliconics.far;

import dev.siliconics.core.net.NetGraph;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import java.util.Objects;

/** Joins without a cable. Each has an id its owner keeps, so asking twice changes nothing. */
public final class Bridges {
    private Bridges() {}

    public static void join(Networks n, int id, NetDevice a, NetDevice b, double gb) {
        NetGraph.Bridge there = n.graph().bridge(id);
        if (there != null && (there.a() == a.id() && there.b() == b.id() || there.a() == b.id() && there.b() == a.id())) {
            // A change of speed rebuilds the network, so say nothing when there is none.
            if (there.gb() != gb) n.bridgeSpeed(id, a, gb);
        } else n.bridge(id, a, b, gb);
    }

    public static void cut(Networks n, int id) {
        NetGraph.Bridge there = n.graph().bridge(id);
        if (there == null) return;
        // Every loaded device of the network has to look again, also when neither end of the bridge is loaded.
        n.unbridge(id, n.graph().networkOf(there.a()).stream().map(n::device).filter(Objects::nonNull).toArray(NetDevice[]::new));
    }

    static boolean open(Networks n, int id) {
        NetGraph.Bridge there = n.graph().bridge(id);
        return there != null && there.gb() > 0;
    }
}
