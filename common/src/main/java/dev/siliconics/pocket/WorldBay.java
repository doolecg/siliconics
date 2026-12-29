package dev.siliconics.pocket;

import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.CraftRunner;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.platform.Buffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.item.ItemStack;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** The world disks of a quantum computer. Each one that is switched on runs while there is energy, memory and qubits for it. */
public final class WorldBay {
    public static final int SLOTS = 4;
    private static final int MOST = 99;
    /** A world that stopped for want of energy waits until there is enough for this many ticks. */
    private static final int RESERVE = 100;
    /** Ticks between two counts of the memory of the network. */
    private static final int COUNT = 20;

    public enum Status { EMPTY, OFF, RUNNING, NOT_STARTED, NO_QUBITS, NO_RAM, NO_POWER, LOST, ELSEWHERE }

    private final Pockets.Keeper computer;
    private final List<ItemStack> disks;
    private final Runnable changed;
    private final boolean[] off = new boolean[SLOTS];
    private final Status[] status = {Status.EMPTY, Status.EMPTY, Status.EMPTY, Status.EMPTY};
    private final int[] running = new int[SLOTS];
    private final int[] order = {0, 1, 2, 3};
    private int qubits;
    private double ramMb;
    private @Nullable Ram ram;

    private static final class Ram {
        private final Map<WorldBay, Double> reservations = new IdentityHashMap<>();
        private double reserved, capacity;
        private long nextCount = Long.MIN_VALUE;

        Ram(Network network) {
            for (Pockets.Seat seat : network.all(Pockets.Seat.class)) {
                WorldBay bay = seat.keeper().worlds();
                reserve(bay, bay.ramMb());
            }
        }

        double available(WorldBay bay, Network network) {
            long now = network.now();
            if (now >= nextCount) {
                capacity = 0;
                for (NetDevice device : network.devices()) capacity += Math.max(0, device.compute().ramMb());
                nextCount = now + COUNT;
            }
            return Math.max(0, capacity - reserved + reservations.getOrDefault(bay, 0.0));
        }

        void reserve(WorldBay bay, double amount) {
            Double before = amount == 0 ? reservations.remove(bay) : reservations.put(bay, amount);
            reserved += amount - (before == null ? 0 : before);
        }
    }

    public WorldBay(Pockets.Keeper computer, List<ItemStack> disks, Runnable changed) { this.computer = computer; this.disks = disks; this.changed = changed; }

    /** Qubits the running worlds take. */
    public int qubits() { return qubits; }
    /** Memory the running worlds take from the network. */
    public double ramMb() { return ramMb; }
    public Status status(int slot) { return status[slot]; }
    public boolean on(int slot) { return !off[slot]; }
    public void toggle(int slot) { off[slot] = !off[slot]; changed.run(); }
    public ItemStack disk(int slot) { return disks.get(slot); }
    public boolean busy() {
        for (int id : running) if (id != 0) return true;
        return false;
    }

    /** Runs what it can for one tick. */
    public void tick(WorldServer level, boolean started, int haveQubits, @Nullable Buffer energy, @Nullable Network network) {
        Ram nextRam = network == null || !started ? null : network.memo(Ram.class, Ram::new);
        if (ram != nextRam) {
            if (ram != null) ram.reserve(this, 0);
            ram = nextRam;
        }
        double haveRam = nextRam == null ? 0 : nextRam.available(this, network);
        int usedQubits = 0;
        double usedRam = 0;
        order();
        for (int i : order) {
            ItemStack disk = disks.get(i);
            Pocket p = disk.isEmpty() ? null : Pockets.on(level.getMinecraftServer(), disk);
            Status now = p == null ? disk.isEmpty() ? Status.EMPTY : Status.LOST : off[i] ? Status.OFF : check(p, i, started, haveQubits - usedQubits, haveRam - usedRam, energy);
            // Another disk may have been put in while the old one ran.
            if (running[i] != 0 && (now != Status.RUNNING || running[i] != p.id())) {
                Pockets.stop(level.getMinecraftServer(), running[i], computer);
                running[i] = 0;
            }
            if (now == Status.RUNNING) {
                energy.extract(p.running(), true);
                usedQubits += p.qubits();
                usedRam += p.ramMb();
                Pockets.run(level.getMinecraftServer(), p, computer);
                running[i] = p.id();
            }
            status[i] = now;
        }
        qubits = usedQubits;
        ramMb = usedRam;
        if (ram != null) ram.reserve(this, usedRam);
    }
    /** The slots by the priority of their worlds, and from the first to the last among equals. */
    private void order() {
        for (int i = 1; i < SLOTS; i++) for (int k = i; k > 0 && before(order[k], order[k - 1]); k--) {
            int was = order[k];
            order[k] = order[k - 1];
            order[k - 1] = was;
        }
    }
    private boolean before(int a, int b) { return priority(a) != priority(b) ? priority(a) > priority(b) : a < b; }
    public int priority(int slot) { return Stacks.getOrDefault(disks.get(slot), Pockets.PRIORITY.get(), 0); }
    public void priority(int slot, int to) {
        if (disks.get(slot).isEmpty()) return;
        Stacks.set(disks.get(slot), Pockets.PRIORITY.get(), Math.clamp(to, -MOST, MOST));
        // Orders go to the machines of the world with the highest number.
        CraftRunner.changed(computer.link().network());
        changed.run();
    }
    int priorityOf(int world) {
        for (int i = 0; i < SLOTS; i++) if (running[i] == world) return priority(i);
        return 0;
    }
    /** Where one more disk could go, or -1. */
    int free() {
        for (int i = 0; i < SLOTS; i++) if (disks.get(i).isEmpty()) return i;
        return -1;
    }
    /** Takes a disk from a loader and switches its world on. */
    void put(int slot, ItemStack disk) {
        disks.set(slot, disk);
        off[slot] = false;
        changed.run();
    }
    ItemStack take(int slot) {
        ItemStack out = disks.set(slot, ItemStack.EMPTY);
        changed.run();
        return out;
    }

    private Status check(Pocket p, int slot, boolean started, int freeQubits, double freeRam, @Nullable Buffer energy) {
        if (!started || energy == null) return Status.NOT_STARTED;
        Pockets.Keeper by = Pockets.keeper(p.id());
        if (by != null && (by != computer || running[slot] != p.id() && here(p.id()))) return Status.ELSEWHERE;
        if (freeQubits < p.qubits()) return Status.NO_QUBITS;
        if (freeRam < p.ramMb()) return Status.NO_RAM;
        return energy.stored() < p.running() * (status[slot] == Status.RUNNING ? 1 : RESERVE) ? Status.NO_POWER : Status.RUNNING;
    }
    private boolean here(int world) {
        for (int id : running) if (id == world) return true;
        return false;
    }

    public void stop(WorldServer level) {
        for (int i = 0; i < SLOTS; i++) {
            if (running[i] == 0) continue;
            Pockets.stop(level.getMinecraftServer(), running[i], computer);
            running[i] = 0;
            status[i] = Status.NOT_STARTED;
        }
        qubits = 0;
        ramMb = 0;
        if (ram != null) {
            ram.reserve(this, 0);
            ram = null;
        }
    }

    /** The sockets inside the running worlds, which share the power of the computer. */
    public List<NetDevice> sockets() {
        List<NetDevice> out = new ArrayList<>();
        for (int id : running) if (id != 0) for (WorldSocket s : Pockets.sockets(id)) if (s.computer() == computer) out.add(s.device());
        return out;
    }

    public void save(ValueOutput out) { for (int i = 0; i < SLOTS; i++) if (off[i]) out.putBoolean("world_off" + i, true); }
    public void load(ValueInput in) { for (int i = 0; i < SLOTS; i++) off[i] = in.getBooleanOr("world_off" + i, false); }
}
