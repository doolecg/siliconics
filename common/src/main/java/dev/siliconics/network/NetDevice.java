package dev.siliconics.network;

import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.core.CableType;
import dev.siliconics.core.net.Role;
import dev.siliconics.platform.EnergyPort;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * One thing a cable can plug into. A block entity owns one of these, or several if it holds several machines, as a rack does.
 * Only the server uses it. Nothing here ticks by itself: the network calls {@link #work} when the time it asked for has come.
 */
public abstract class NetDevice {
    /** Power sockets are numbered from here. Data ports are numbered from 0. */
    public static final int POWER_PORT = 100;
    /** Power cables a machine takes. More than one, so that power can go on from one machine to the next. */
    public static final int POWER_SOCKETS = 4;
    /** Returned by {@link #work} to sleep until {@link #wake} is called. */
    public static final int SLEEP = 0;

    /** What a computer adds to its network. */
    public record Compute(double operations, double ramMb, int batch, int qubits) {
        public static final Compute NONE = new Compute(0, 0, 1, 0);
    }

    public final BlockEntity host;
    /** Which machine of the block entity this is, or 0 if it holds one. Must not change while the device exists. */
    public final int slot;
    /** The slot the device had before its block was turned round, or {@link #slot}. */
    int formerSlot;

    long id;
    @Nullable Network network;
    long due = Long.MAX_VALUE;
    double power;
    /** Watts it gets this tick. Only the power grid uses this. */
    double got;
    int plans;
    /** When it last had energy to give. Only the power grid uses this. */
    long gave = Long.MIN_VALUE / 2;
    private String name = "";
    /** Translation key of the error that stopped this device, or null. Whether the log has said so already. */
    private @Nullable String crash;
    private boolean crashLogged;
    /** Whether the network stopped the device itself, as opposed to a part of it that notes its own errors. */
    boolean stopped;
    /** Time spent in {@link #work} in the window being counted, and in the last full one, in nanoseconds. For the profile command. */
    long spent, cost;

    protected NetDevice(BlockEntity host, int slot) { this.host = host; this.slot = formerSlot = slot; }

    /** Name of the kind of device, as a translation key. It also names the device on the map until the player does. */
    public abstract String kind();
    public Role role() { return Role.END; }
    /** Number of data ports now. Call {@link #portsChanged} after it changes. */
    public int ports() { return 1; }
    public int powerPorts() { return 0; }
    /** Whether a data port takes fibre. */
    public boolean takesFibre(int port) { return false; }
    /** Whether a data port takes copper data cable. */
    public boolean takesCopper(int port) { return true; }
    /** How fast a data port can go, in Gb. A run is as fast as the slowest of its cable and its two end ports. */
    public double portGb(int port) { return Double.POSITIVE_INFINITY; }
    /** Whether one more cable of this kind may plug in, whichever port it gets. */
    public boolean accepts(CableType type) { return type != CableType.HEAVY; }
    /** Whether a data run may be served on its way past, without using a port. */
    public boolean tappable() { return true; }
    /** True if the two sides are one cable, so that its length limit covers both. */
    public boolean passesCable() { return false; }

    /** Off means no traffic passes. Call {@link #changed} after it changes. */
    public boolean on() { return true; }
    /** Watts this device would like now. */
    public double wants() { return 0; }
    /** True for a device that only fills a store of its own. It gets what is left once every other device has enough. */
    public boolean canWait() { return false; }
    /** True for a battery. It is filled last, and never from another battery, or two of them would pass the same energy to and fro for ever. */
    public boolean stores() { return false; }
    /** Energy this device can give to others, or null. Read every tick while anything on the same power cable draws. */
    public @Nullable EnergyPort source() { return null; }
    /** A source with a lower number is used first. A battery uses 1 so it is kept for when nothing else is left. */
    public int sourceOrder() { return 0; }
    /** True if copper runs on this device carry power onwards. */
    public boolean passesPower() { return role() != Role.END || powerPorts() > 0; }
    /** Devices this one shares power with as if a power cable joined them. Each of them must list this one. */
    public List<NetDevice> powerLinks() { return List.of(); }
    /** False if a copper run from another device cannot power this one. A power injector still can. */
    public boolean copperFed() { return true; }
    /** Watts this device can add to copper runs from its own supply, on top of what they already carry. */
    public double copperBoost() { return 0; }
    /** Called each tick with the energy delivered, in watts. Only for devices that want power. */
    public void powered(double watts) {}
    /** Ticks without any power before a device that runs goes off. */
    private static final int DIP = 20;
    private long fed = Long.MIN_VALUE / 2;
    /**
     * For {@link #powered}, in a device that goes on and off with its supply: whether it counts as powered. At once when power
     * comes, and until it has been gone for a while, because each change builds the network again and a poor supply may give
     * nothing every other tick.
     *
     * @param was whether it counted as powered until now
     */
    protected final boolean holds(double watts, boolean was) {
        long now = networks().now();
        if (watts > 0) fed = now;
        return watts > 0 || was && now - fed < DIP;
    }
    private double fraction;
    /** The whole FE in the watts of one tick. What is left of an FE is kept for the next tick. */
    protected final long wholeFe(double watts) {
        fraction += watts / PowerGrid.WATTS_PER_FE.get();
        long whole = (long) fraction;
        fraction -= whole;
        return whole;
    }

    /** What this device computes now. Read when the network changes and once a second. */
    public Compute compute() { return Compute.NONE; }
    /** Stores this device offers. Read when the network changes. Call {@link #changed} after the list changes. */
    public List<Mount> mounts() { return List.of(); }

    /** Call before the device joins, for one made anew in another slot because its block was turned round. It keeps its id. */
    public final void turnedFrom(int slot) { formerSlot = slot; }

    /**
     * The block that holds the other half of what this device moves to and from storage in {@link #work}. The storage
     * journal goes by its chunk to tell, after a server was killed, which moves were saved on both sides.
     */
    public BlockPos touches() { return host.getBlockPos(); }
    /** Runs when {@link #wake} said so. Returns the number of ticks until the next run, or {@link #SLEEP}. */
    public int work(Network network, long now) { return SLEEP; }
    /** The device has its id and is known to the network list. Runs once each time it loads, before it joins a network. */
    public void attached() {}
    public void simulationChanged() {}
    /** The device is part of this network from now on. Also called after the members of the network changed. */
    public void joined(Network network) {}

    public Component name() { return name.isEmpty() ? Component.translatable(kind()) : Component.literal(name); }
    public String customName() { return name; }
    public void rename(String name) { this.name = name.strip(); host.setChanged(); changed(); }
    /** Translation key of what is broken in this device, or null. The network map marks it. */
    public @Nullable String fault() { return crash; }

    /** Ticks a device that stopped after an error waits before it works again. A change made to it by a player does not wait. */
    public static final int RETRY = 600;
    /** Translation key of the error that stopped this device, or null. It shows on the warning monitor whatever {@link #fault} says. */
    public final @Nullable String crashed() { return crash; }
    /**
     * Notes that something in this device threw, so that the rest of the network goes on. The first error is logged with
     * where the device is, and then none until it has worked again, so that a device that fails each time does not fill the log.
     */
    public final void crashed(String what, Throwable error) {
        crash = "siliconics.fault.crashed";
        if (crashLogged) return;
        crashLogged = true;
        Siliconics.LOG.error("{} of {} at {} {} {} in {} (network {}) stopped after an error and will try again in {} seconds", what, kind(), pos().getX(), pos().getY(), pos().getZ(),
                level().dimension().identifier(), network == null ? 0 : network.id, RETRY / 20, error);
    }
    /** For the network: an error in one of its calls into the device, which clears itself when the device next works. */
    final void stopped(String what, Throwable error) {
        crashed(what, error);
        stopped = true;
    }
    /** The device worked again. */
    public final void recovered() {
        crash = null;
        crashLogged = false;
    }
    /** Starts a new window of the cost count. Called about once a second. A device with parts that cost time on their own counts them too. */
    public void window() {
        cost = spent;
        spent = 0;
    }
    /** The part of this device that cost the most in the last window, for the profile command, or null. */
    public @Nullable Component busiest() { return null; }
    /** Nanoseconds this device used in the last window. */
    public final long cost() { return cost; }
    /** What is wrong with this device, for the warning monitor. Read once a second while one is on the network. */
    public List<Warning> warnings() {
        if (fault() != null) return List.of(new Warning(true, Component.translatable(fault())));
        if (canWait() || stores() || power() >= 0.99) return List.of();
        return List.of(new Warning(power() <= 0, Text.of(power() <= 0 ? "warning.no_power" : "warning.low_power")));
    }
    /** Opens the screen of this device, for instance from the network map. Returns false if it has none. */
    public boolean open(ServerPlayer player) { return false; }

    public final long id() { return id; }
    public final BlockPos pos() { return host.getBlockPos(); }
    public final ServerLevel level() { return (ServerLevel) host.getLevel(); }
    public final Networks networks() { return Networks.of(level().getServer()); }
    /** The network this device is in, or null while it is off, unloaded or not yet attached. */
    public final @Nullable Network network() { return network; }
    /** 0 to 1: how much of the wanted power arrives. A device that wants nothing always has 1. */
    public final double power() { return wants() <= 0 ? 1 : power; }

    /** Asks the network to call {@link #work} after this many ticks, or sooner if it already planned to. */
    public final void wake(int ticks) { if (network != null) network.schedule(this, network.now() + Math.max(1, ticks)); }
    /** Tells the network that {@link #on}, {@link #mounts}, {@link #compute} or the name changed. */
    public final void changed() { if (id != 0 && host.getLevel() instanceof ServerLevel) networks().deviceChanged(this); }
    /** Tells the network that the number of ports changed. Runs in ports that no longer exist are cut. */
    public final void portsChanged() { if (id != 0 && host.getLevel() instanceof ServerLevel) networks().portsChanged(this); }

    public void save(ValueOutput out) {
        out.putLong("device", id);
        if (!name.isEmpty()) out.putString("name", name);
    }

    /** Settings that the networks keep for this device, to go with it when it is carried off as an item. */
    public void pack(ValueOutput out) {}
    /** Puts the settings from {@link #pack} back. The device has its id. */
    public void unpack(ValueInput in) {}

    public void load(ValueInput in) {
        if (id == 0) id = in.getLongOr("device", 0);
        name = in.getStringOr("name", "");
    }
}
