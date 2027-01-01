package dev.siliconics.energy;

import dev.siliconics.core.sound.Hums;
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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** A store that gives all it holds at once. A quantum computer needs one to start. */
public final class CapacitorEntity extends EnergyStore implements Audible {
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
        @Override public Runnable undo() { return energy.undo(); }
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

    CapacitorEntity(BlockPos pos, BlockState state) { super(Energy.CAPACITOR_TYPE.get(), pos, state); }

    private @Nullable Cryostat core() { return core != null && core.isRemoved() ? null : core; }
    public void core(@Nullable Cryostat computer) { core = computer; }
    @Override protected boolean taken() { return core() != null; }
    @Override protected NetDevice device() { return device; }
    @Override public Buffer energy() { return energy; }
    @Override long[] stake() { return new long[] {energy.stored(), energy.capacity()}; }
    @Override public EnergyPort energyAt(@Nullable Direction side) { return port; }
    long[] flow() { return flow.rates(level.getGameTime()); }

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

    @Override public void serverTick(ServerLevel level) {
        if (level.getGameTime() % 20 != 0) return;
        int step = humStep(hum, flow(), Energy.CAPACITOR_RATE.get());
        if (step == hum) return;
        hum = step;
        sync();
    }
    @Override public void hum(Audible.Voices out) { if (hum > 0) out.add(Sounds.CAPACITOR_LOOP, Hums.load(hum)); }
    @Override protected void saveLook(ValueOutput out) { out.putInt("hum", hum); }
    @Override protected void loadLook(ValueInput in) { hum = in.getIntOr("hum", 0); }

    @Override protected void broken(ServerLevel level, BlockPos pos) { Frame.changed(level, pos); }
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

    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new StoreMenu(id, inventory, this); }
}
