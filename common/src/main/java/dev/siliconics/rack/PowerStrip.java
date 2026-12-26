package dev.siliconics.rack;

import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import java.util.List;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** One power socket that feeds every unit in the rack. It also takes FE straight from blocks that give it. */
public final class PowerStrip extends NetDevice {
    private final RackEntity rack;
    private final Buffer energy;
    private boolean running;

    PowerStrip(RackEntity rack, int slot) {
        super(rack, slot);
        this.rack = rack;
        energy = new Buffer(20_000, rack::setChanged);
    }

    public boolean running() { return running; }
    Buffer energy() { return energy; }

    @Override public String kind() { return "siliconics.device.power_strip"; }
    @Override public int ports() { return 0; }
    @Override public int powerPorts() { return POWER_SOCKETS; }
    @Override public double wants() { return Rack.STRIP_WATTS.get(); }
    @Override public void powered(double watts) {
        if (watts > 0 == running) return;
        running = watts > 0;
        rack.changedLook();
    }
    @Override public @Nullable EnergyPort source() { return energy.stored() > 0 ? energy : null; }
    @Override public List<NetDevice> powerLinks() { return rack.powerLinks(this); }

    @Override public void save(ValueOutput out) { super.save(out); energy.save(out); }
    @Override public void load(ValueInput in) { super.load(in); energy.load(in); }
}
