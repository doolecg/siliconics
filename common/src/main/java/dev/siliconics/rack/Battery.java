package dev.siliconics.rack;

import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import java.util.List;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Charges from the rack's power strip and gives back when nothing else can. It is one more source of the strip's group, used
 * last, so it takes over in the same tick the supply stops.
 */
public final class Battery extends NetDevice {
    /** Ticks after it last gave energy before it asks to charge again. */
    private static final int REST = 20;

    private final RackEntity rack;
    private final Buffer energy;
    private final EnergyPort outlet;
    private long gave = Long.MIN_VALUE / 2;
    /** The lights that the rack was last told to show. */
    private int shown = -1;

    Battery(RackEntity rack, int slot) {
        super(rack, slot);
        this.rack = rack;
        energy = new Buffer(Rack.BATTERY_FE.get(), rack::setChanged);
        outlet = new EnergyPort() {
            @Override public long stored() { return energy.stored(); }
            @Override public long capacity() { return energy.capacity(); }
            @Override public long insert(long amount, boolean commit) { return 0; }
            @Override public long extract(long amount, boolean commit) {
                long n = energy.extract(amount, commit);
                if (commit && n > 0) { gave = networks().now(); showCharge(); }
                return n;
            }
        };
    }

    public Buffer energy() { return energy; }
    /** Draws the rack again only when a light goes on or off, not with every FE. */
    private void showCharge() {
        int now = bars();
        if (now == shown) return;
        shown = now;
        rack.changedLook();
    }
    /** How many of the three lights are lit: none when it is all but empty. */
    public int bars() { return energy.stored() <= energy.capacity() / 100 ? 0 : (int) Math.min(3, 1 + energy.stored() * 3 / Math.max(1, energy.capacity())); }
    private boolean discharging() { return id() != 0 && networks().now() - gave <= REST; }

    @Override public String kind() { return "siliconics.device.battery_backup"; }
    @Override public int ports() { return 0; }
    @Override public double wants() {
        if (energy.stored() >= energy.capacity() || !rack.stripped() || discharging()) return 0;
        return Rack.BATTERY_CHARGE_WATTS.get();
    }
    @Override public void powered(double watts) {
        if (watts <= 0) return;
        if (energy.insert(wholeFe(watts), true) > 0) showCharge();
    }
    @Override public @Nullable EnergyPort source() { return energy.stored() > 0 ? outlet : null; }
    @Override public int sourceOrder() { return 1; }
    @Override public boolean stores() { return true; }
    @Override public boolean passesPower() { return false; }
    @Override public List<NetDevice> powerLinks() { return rack.powerLinks(this); }

    @Override public void save(ValueOutput out) { super.save(out); energy.save(out); }
    @Override public void load(ValueInput in) { super.load(in); energy.load(in); }
}
