package dev.siliconics.cable;

import dev.siliconics.core.CableType;
import dev.siliconics.core.net.Role;
import dev.siliconics.network.NetDevice;

/** Where cables of one kind and colour are joined inside a cable block. It passes on whatever the cables carry, and goes once fewer than two are left. */
final class Joint extends NetDevice {
    /** Slots below this belong to the parts on the six sides. */
    static final int SLOTS = 10;
    private static final int MOST = 8;
    final CableType type;

    Joint(CableEntity cable, int slot, CableType type) { super(cable, slot); this.type = type; }

    @Override public String kind() { return "siliconics.device.cable_joint"; }
    @Override public Role role() { return Role.SWITCH; }
    @Override public int ports() { return type.carriesData() ? MOST : 0; }
    @Override public int powerPorts() { return type.carriesData() ? 0 : MOST; }
    @Override public boolean takesFibre(int port) { return true; }
    @Override public boolean accepts(CableType other) { return other == type; }
    @Override public boolean tappable() { return false; }
    /** A longer way round through a joint is still one cable, so its length limit holds. */
    @Override public boolean passesCable() { return true; }
}
