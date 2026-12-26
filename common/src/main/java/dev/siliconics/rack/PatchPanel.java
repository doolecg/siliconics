package dev.siliconics.rack;

import com.mojang.serialization.Codec;
import dev.siliconics.core.CableType;
import dev.siliconics.core.net.PortRef;
import dev.siliconics.core.net.Run;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import java.util.Arrays;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Where thick cables from the room arrive at the back of a rack, each on its own. A cable lands on a numbered port. If the player has linked that port
 * to a unit, the run is moved on to the first free port of the unit, so the panel adds no hop, no length and no speed limit.
 * The cable itself stays plugged in where it is.
 */
public class PatchPanel extends NetDevice {
    public static final int PORTS = 24;

    private final RackEntity rack;
    /** For each port: the rack unit it leads to, or -1. */
    private final int[] to = new int[PORTS];
    /** For each port whose run was moved on: the run, and the device that now holds its end. */
    private final int[] run = new int[PORTS];
    private final long[] holder = new long[PORTS];

    PatchPanel(RackEntity rack, int slot) {
        super(rack, slot);
        this.rack = rack;
        Arrays.fill(to, -1);
    }

    /** The rack unit a port leads to, or -1. */
    public int link(int port) { return to[port]; }
    /** Sets the unit a port leads to, or -1 for none, and moves the cable there. */
    void link(int port, int unit) {
        to[port] = unit;
        host.setChanged();
        reconcile();
    }

    /** True while the run that landed on this port is on a unit. */
    private boolean moved(int port) { return run[port] != 0 && networks().graph().run(run[port]) != null; }

    /** The run plugged into this port, whether it is still here or already moved on, or 0. */
    public int runAt(int port) {
        if (moved(port)) return run[port];
        PortRef here = new PortRef(id(), port);
        for (Run r : networks().graph().runsOf(id())) if (r.a().equals(here) || r.b().equals(here)) return r.id();
        return 0;
    }
    /** True if the cable on this port has reached its unit. */
    public boolean through(int port) { return moved(port); }

    /** Moves each cable to where its link says it should be. */
    void reconcile() {
        if (id() == 0) return;
        for (int port = 0; port < PORTS; port++) {
            if (moved(port)) {
                NetDevice wanted = rack.linkable(to[port]);
                if (wanted == null || wanted.id() != holder[port]) back(port);
            } else run[port] = 0;
            if (run[port] == 0) forward(port);
        }
        rack.changedLook();
    }

    private void forward(int port) {
        NetDevice unit = rack.linkable(to[port]);
        int landed = runAt(port);
        if (unit == null || unit.id() == 0 || landed == 0) return;
        CableType type = networks().graph().run(landed).type();
        OptionalInt free = networks().freePort(unit, type);
        if (free.isEmpty() || !networks().repatch(landed, id(), new PortRef(unit.id(), free.getAsInt()))) return;
        run[port] = landed;
        holder[port] = unit.id();
        host.setChanged();
    }

    /** Brings one cable back from its unit to its port. */
    private void back(int port) {
        if (moved(port)) networks().repatch(run[port], holder[port], new PortRef(id(), port));
        run[port] = 0;
        host.setChanged();
    }

    /** Takes every cable back from a unit, or from all units for null. The links stay. */
    void unpatch(@Nullable NetDevice unit) {
        for (int port = 0; port < PORTS; port++) if (moved(port) && (unit == null || holder[port] == unit.id())) back(port);
    }
    /** The unit is gone, so no port leads there any more. */
    void forget(int unit) {
        for (int port = 0; port < PORTS; port++) if (to[port] == unit) to[port] = -1;
        host.setChanged();
    }

    /** 0 with nothing plugged in, 1 when every cable has reached its unit, 2 while one waits. */
    int light() {
        if (id() == 0) return 0;
        int light = 0;
        for (int port = 0; port < PORTS; port++) {
            if (runAt(port) == 0) continue;
            if (!through(port)) return 2;
            light = 1;
        }
        return light;
    }

    @Override public String kind() { return "siliconics.device.patch_panel"; }
    @Override public int ports() { return PORTS; }
    /** A port whose cable was moved on is still taken. */
    @Override public boolean takesCopper(int port) { return !moved(port); }
    @Override public boolean takesFibre(int port) { return !moved(port); }
    @Override public boolean tappable() { return false; }
    @Override public void joined(Network network) { wake(1); }
    @Override public int work(Network network, long now) { reconcile(); return SLEEP; }

    @Override public void save(ValueOutput out) {
        super.save(out);
        out.store("to", Codec.INT.listOf(), Arrays.stream(to).boxed().toList());
        out.store("runs", Codec.INT.listOf(), Arrays.stream(run).boxed().toList());
        out.store("holders", Codec.LONG.listOf(), Arrays.stream(holder).boxed().toList());
    }
    @Override public void load(ValueInput in) {
        super.load(in);
        List<Integer> links = in.read("to", Codec.INT.listOf()).orElse(List.of()), runs = in.read("runs", Codec.INT.listOf()).orElse(List.of());
        List<Long> holders = in.read("holders", Codec.LONG.listOf()).orElse(List.of());
        for (int i = 0; i < PORTS; i++) {
            to[i] = i < links.size() ? links.get(i) : -1;
            run[i] = i < runs.size() ? runs.get(i) : 0;
            holder[i] = i < holders.size() ? holders.get(i) : 0;
        }
    }
}
