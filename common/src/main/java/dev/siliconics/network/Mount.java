package dev.siliconics.network;

import dev.siliconics.core.ResKey;
import dev.siliconics.core.net.NetGraph;
import dev.siliconics.core.storage.Store;
import java.util.function.Predicate;

/**
 * A store offered to the network.
 *
 * @param priority the higher, the sooner it is filled
 * @param take     the higher, the sooner it is emptied. Among equals the one that is filled last goes first
 * @param filter what may be put in. Anything already there can always be taken out.
 * @param vlan   0 for any
 * @param port   the only port of the device that leads to the store, or {@link dev.siliconics.core.net.NetGraph#ANY}
 * @param self   true if the store keeps the network's index up to date by itself, as drives do
 */
public record Mount(NetDevice device, Store store, int priority, int take, Predicate<ResKey> filter, int vlan, int port, boolean self) {
    public Mount(NetDevice device, Store store, int priority, int take, Predicate<ResKey> filter, int vlan, boolean self) { this(device, store, priority, take, filter, vlan, NetGraph.ANY, self); }
}
