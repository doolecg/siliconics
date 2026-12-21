package dev.siliconics.rack;

import dev.siliconics.core.net.Role;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;

/**
 * Where a rack meets the cables of the room: the network entry in its casing and the row of sockets at the foot of its back.
 * Every rack has one. It passes on whatever comes in, and leads take it from there to the units.
 */
final class RackSocket extends NetDevice {
    private static final int PORTS = 16;
    private final RackEntity rack;

    RackSocket(RackEntity rack) { super(rack, RackEntity.SOCKET); this.rack = rack; }

    @Override public String kind() { return "siliconics.device.rack_socket"; }
    @Override public Role role() { return Role.SWITCH; }
    @Override public int ports() { return PORTS; }
    @Override public boolean takesFibre(int port) { return true; }
    @Override public boolean tappable() { return false; }
    @Override public void joined(Network network) { rack.changedLook(); }
}
