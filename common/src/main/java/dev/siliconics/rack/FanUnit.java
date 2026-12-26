package dev.siliconics.rack;

import dev.siliconics.network.NetDevice;
import java.util.List;

/** Fans that add cooling to every computer in the rack while they have power. */
public final class FanUnit extends NetDevice {
    private final RackEntity rack;
    private boolean running;

    FanUnit(RackEntity rack, int slot) { super(rack, slot); this.rack = rack; }

    public boolean running() { return running; }

    @Override public String kind() { return "siliconics.device.fan_unit"; }
    @Override public int ports() { return 0; }
    @Override public int powerPorts() { return POWER_SOCKETS; }
    @Override public double wants() { return Rack.FAN_WATTS.get(); }
    @Override public void powered(double watts) {
        if (watts > 0 == running) return;
        running = watts > 0;
        rack.changedLook();
    }
    @Override public List<NetDevice> powerLinks() { return rack.powerLinks(this); }
}
