package dev.siliconics.energy;

import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.CableType;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.PowerGrid;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.Frame;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * Takes what the other sources on its power cable have to spare and gives it back when they fall short. Stores that touch work
 * as one. It does nothing by itself: the power grid and other mods move the energy.
 */
public final class EnergyStore extends MachineEntity implements MenuProvider, Faces.Energy {
    private static final int MOST_SHARED = 512, WINDOW = 20;

    private final boolean burst;
    private final Buffer energy;
    private final EnergyPort port;
    private final Cell device = new Cell();
    /** The last tick energy was taken and how much of it, for the limit of the battery bank. */
    private long tick, taken;
    /** The quantum computer this is built into, which then has all of its energy to itself. */
    private @Nullable Cryostat core;
    private long in, out, sampled, inBefore, outBefore, inRate, outRate;

    EnergyStore(BlockPos pos, BlockState state, boolean burst) {
        super(burst ? Energy.CAPACITOR_TYPE.get() : Energy.BANK_TYPE.get(), pos, state);
        this.burst = burst;
        energy = new Buffer(capacity(burst), this::filled);
        port = new EnergyPort() {
            @Override public long stored() { return energy.stored(); }
            @Override public long capacity() { return energy.capacity(); }
            @Override public long insert(long amount, boolean commit) {
                long n = energy.insert(amount, commit);
                if (commit) in += n;
                return n;
            }
            @Override public long extract(long amount, boolean commit) {
                long n = energy.extract(Math.min(amount, left()), commit);
                if (commit) { taken += n; out += n; }
                return n;
            }
        };
    }

    static long capacity(boolean burst) { return (burst ? Energy.CAPACITOR_FE : Energy.BANK_FE).get(); }
    private long rate() { return (burst ? Energy.CAPACITOR_RATE : Energy.BANK_RATE).get(); }

    /** What it may still give this tick. */
    private long left() {
        if (burst || level == null) return Long.MAX_VALUE;
        long now = level.getGameTime();
        if (now != tick) { tick = now; taken = 0; }
        return Math.max(0, rate() - taken);
    }

    private final class Cell extends NetDevice {
        private double carry;

        Cell() { super(EnergyStore.this, 0); }
        @Override public String kind() { return getBlockState().getBlock().getDescriptionId(); }
        @Override public int ports() { return 0; }
        @Override public int powerPorts() { return POWER_SOCKETS; }
        @Override public boolean accepts(CableType type) { return true; }
        @Override public boolean copperFed() { return false; }
        // In a quantum computer it is a part that has to fill up, from battery banks as well, once everything else has its share.
        @Override public boolean stores() { return core() == null; }
        @Override public boolean canWait() { return core() != null; }
        @Override public @Nullable EnergyPort source() { return core() == null ? port : null; }
        @Override public void attached() { if (burst) Frame.changed(level(), pos()); }
        // What has to come at once is better kept for when only it can give that.
        @Override public int sourceOrder() { return burst ? 2 : 1; }
        @Override public double wants() {
            // The grid plans half a second ahead, so there has to be room for all of that or energy would be thrown away.
            long fe = Math.min(rate(), (energy.capacity() - energy.stored()) / 10);
            return fe * PowerGrid.WATTS_PER_FE.get();
        }
        @Override public void powered(double watts) {
            double fe = watts / PowerGrid.WATTS_PER_FE.get() + carry;
            long whole = (long) fe;
            carry = fe - whole;
            port.insert(whole, true);
        }
        @Override public List<NetDevice> powerLinks() {
            List<NetDevice> out = new ArrayList<>();
            for (EnergyStore s : beside()) out.add(s.device);
            if (core() != null) out.add(core.link());
            return out;
        }
        @Override public boolean open(ServerPlayer player) { return EnergyStore.this.open(player); }
    }

    private @Nullable Cryostat core() { return core != null && core.isRemoved() ? null : core; }
    public void core(@Nullable Cryostat computer) { core = computer; }
    public NetDevice cell() { return device; }
    public Buffer energy() { return energy; }
    public boolean burst() { return burst; }
    @Override protected NetDevice device() { return device; }
    @Override public EnergyPort energyAt(@Nullable Direction side) { return port; }

    private List<EnergyStore> beside() {
        List<EnergyStore> out = new ArrayList<>(6);
        if (level != null) for (Direction d : Direction.values()) {
            BlockPos at = getBlockPos().relative(d);
            if (level.isLoaded(at) && level.getBlockEntity(at) instanceof EnergyStore s && s.device.id() != 0 && s.core() == null && core() == null) out.add(s);
        }
        return out;
    }
    /** This store and every one that touches it, directly or through others. */
    Set<EnergyStore> shared() {
        Set<EnergyStore> found = new LinkedHashSet<>(Set.of(this));
        ArrayDeque<EnergyStore> todo = new ArrayDeque<>(found);
        while (!todo.isEmpty() && found.size() < MOST_SHARED) for (EnergyStore s : todo.remove().beside()) if (found.add(s)) todo.add(s);
        return found;
    }

    /** FE a tick that came in and went out over the last second. */
    long[] flow() {
        long now = level.getGameTime(), gone = now - sampled;
        if (gone >= WINDOW) {
            // Nobody has looked for a while, so the old figures say nothing about now.
            boolean stale = gone > 3 * WINDOW;
            inRate = stale ? 0 : (in - inBefore) / gone;
            outRate = stale ? 0 : (out - outBefore) / gone;
            inBefore = in; outBefore = out; sampled = now;
        }
        return new long[] {inRate, outRate};
    }

    private void filled() {
        setChanged();
        if (level == null || level.isClientSide()) return;
        BlockState state = getBlockState();
        if (!state.hasProperty(StoreBlock.CHARGE)) return;
        int shown = state.getValue(StoreBlock.CHARGE);
        double bars = energy.stored() * 4.0 / energy.capacity();
        // A bar goes out a little later than it comes on, so that a level near its edge does not flicker.
        int next = bars >= shown + 1 || bars < shown - 0.05 ? (int) Math.min(4, bars) : shown;
        if (next != shown) level.setBlock(getBlockPos(), state.setValue(StoreBlock.CHARGE, next), 2);
    }

    @Override protected void broken(ServerLevel level, BlockPos pos) { if (burst) Frame.changed(level, pos); }
    @Override protected void save(ValueOutput out) { energy.save(out); }
    @Override protected void load(ValueInput in) { energy.load(in); }

    @Override protected void applyImplicitComponents(DataComponentGetter components) {
        super.applyImplicitComponents(components);
        long charge = components.getOrDefault(Energy.CHARGE.get(), 0L);
        if (charge > energy.stored()) energy.insert(charge - energy.stored(), true);
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (energy.stored() > 0) components.set(Energy.CHARGE.get(), energy.stored());
    }

    @Override public Component getDisplayName() { return device.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new StoreMenu(id, inventory, this); }
}
