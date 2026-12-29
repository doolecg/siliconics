package dev.siliconics.energy;

import dev.siliconics.block.Ticks;
import dev.siliconics.core.sound.Hums;
import dev.siliconics.mc.DataComponentInput;
import dev.siliconics.mc.DataComponentMap;
import dev.siliconics.mc.States;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.PowerGrid;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.quantum.Cryostat;
import dev.siliconics.quantum.Frame;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** A store that gives all it holds at once. A quantum computer needs one to start. */
public final class CapacitorEntity extends EnergyStore implements Ticks, Audible {
    private final Buffer energy = new Buffer(Energy.CAPACITOR_FE.get(), this::filled);
    private final Flow flow = new Flow();
    /** The load step of its hum, which clients are told. */
    private int hum;
    private final EnergyPort port = new EnergyPort() {
        @Override public long stored() { return energy.stored(); }
        @Override public long capacity() { return energy.capacity(); }
        @Override public long insert(long amount, boolean commit) {
            long n = energy.insert(amount, commit);
            if (commit) flow.in(n);
            return n;
        }
        @Override public long extract(long amount, boolean commit) {
            long n = energy.extract(amount, commit);
            if (commit) flow.out(n);
            return n;
        }
    };
    private final NetDevice device = new GridCell() {

        // In a quantum computer it is a part that has to fill up, from battery banks as well, once everything else has its share.
        @Override public boolean stores() { return core() == null; }
        @Override public boolean canWait() { return core() != null; }
        @Override public @Nullable EnergyPort source() { return core() == null ? port : null; }
        @Override public void attached() { Frame.changed(level(), pos()); }
        // What has to come at once is better kept for when only it can give that.
        @Override public int sourceOrder() { return 2; }
        @Override public double wants() {
            // The grid plans half a second ahead, so there has to be room for all of that or energy would be thrown away.
            long fe = Math.min(Energy.CAPACITOR_RATE.get(), (energy.capacity() - energy.stored()) / 10);
            return fe * PowerGrid.WATTS_PER_FE.get();
        }
        @Override public void powered(double watts) {
            port.insert(wholeFe(watts), true);
        }
        @Override public List<NetDevice> powerLinks() {
            List<NetDevice> out = new ArrayList<>();
            for (EnergyStore s : beside()) out.add(s.device());
            if (core() != null) out.add(core.link());
            return out;
        }
    };
    /** The quantum computer this is built into, which then has all of its energy to itself. */
    private @Nullable Cryostat core;

    /** For the game, which makes one this way when it reads a chunk. */
    public CapacitorEntity() { this(BlockPos.ORIGIN, null); }
    CapacitorEntity(BlockPos pos, @Nullable IBlockState state) { super(Energy.CAPACITOR_TYPE.get(), pos, state); }

    private @Nullable Cryostat core() { return core != null && core.isInvalid() ? null : core; }
    public void core(@Nullable Cryostat computer) { core = computer; }
    @Override protected boolean taken() { return core() != null; }
    @Override protected NetDevice device() { return device; }
    @Override public Buffer energy() { return energy; }
    @Override long[] stake() { return new long[] {energy.stored(), energy.capacity()}; }
    @Override public EnergyPort energyAt(@Nullable EnumFacing side) { return port; }
    long[] flow() { return flow.rates(world.getTotalWorldTime()); }

    private void filled() {
        markDirty();
        if (world == null || world.isRemote) return;
        IBlockState state = getBlockState();
        if (!States.hasProperty(state, StoreBlock.CHARGE)) return;
        int shown = state.getValue(StoreBlock.CHARGE);
        double bars = energy.stored() * 4.0 / energy.capacity();
        // A bar goes out a little later than it comes on, so that a level near its edge does not flicker.
        int next = bars >= shown + 1 || bars < shown - 0.05 ? (int) Math.min(4, bars) : shown;
        if (next != shown) become(state.withProperty(StoreBlock.CHARGE, next), 2);
    }

    @Override public void serverTick(WorldServer level) {
        if (level.getTotalWorldTime() % 20 != 0) return;
        int step = humStep(hum, flow(), Energy.CAPACITOR_RATE.get());
        if (step == hum) return;
        hum = step;
        sync();
    }
    @Override public void hum(Audible.Voices out) { if (hum > 0) out.add(Sounds.CAPACITOR_LOOP, Hums.load(hum)); }
    @Override protected void saveLook(ValueOutput out) { out.putInt("hum", hum); }
    @Override protected void loadLook(ValueInput in) { hum = in.getIntOr("hum", 0); }

    @Override protected void broken(WorldServer level, BlockPos pos) { Frame.changed(level, pos); }
    @Override protected void save(ValueOutput out) { energy.save(out); }
    @Override protected void load(ValueInput in) { energy.load(in); }

    @Override protected void applyImplicitComponents(DataComponentInput components) {
        super.applyImplicitComponents(components);
        long charge = components.getOrDefault(Energy.CHARGE.get(), 0L);
        if (charge > energy.stored()) energy.insert(charge - energy.stored(), true);
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (energy.stored() > 0) components.set(Energy.CHARGE.get(), energy.stored());
    }

    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new StoreMenu(id, inventory, this); }
}
