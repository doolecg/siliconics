package dev.siliconics.energy;

import dev.siliconics.block.Ticks;
import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import dev.siliconics.core.bank.Windows.Pane;
import dev.siliconics.core.bank.Windows;
import dev.siliconics.core.sound.Hums;
import dev.siliconics.mc.DataComponentInput;
import dev.siliconics.mc.DataComponentMap;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.PowerGrid;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Platform;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** One block of a power bank. What it holds is its share of a {@link BankPool}, and only up to date while it is in none or that has settled. */
public class BankEntity extends EnergyStore implements Ticks, Audible {
    /** Pixels that the frame of a window is wide. */
    public static final int RING = 1;
    private static final int PANE = 4;

    private final BankTier tier;
    @Nullable BankPool pool;
    long share;
    @Nullable BankSettings settings;
    /** Of its energy, what came with the item it was placed from. An item can carry that twice, in its charge and in saved data. */
    private long brought;
    /** On its way out of the world, so that no new pool takes it in. */
    private boolean leaving, arrived;

    /** The windows on its sides. Chunks are drawn on other threads, so the map is replaced as a whole. */
    private volatile Map<Side, Pane> panes = Map.of();
    private int lit;
    /** The load step of the hum of its bank, which clients are told. */
    private int hum;

    private final long[] gave = new long[6];
    private final Platform.@Nullable Neighbour[] around = new Platform.Neighbour[6];
    private final EnergyPort[] sides = new EnergyPort[7];
    private final Buffer whole = new Buffer(0, () -> {}) {
        @Override public long stored() { return pool().stored(); }
        @Override public long capacity() { return pool().capacity(); }
        @Override public long insert(long amount, boolean commit) { return pool().put(amount, commit); }
        @Override public long extract(long amount, boolean commit) { return pool().take(amount, commit); }
    };
    private final NetDevice device = new GridCell() {

        private boolean leads() { return pool().leader() == BankEntity.this; }
        @Override public void attached() { regroup(); }
        @Override public boolean stores() { return true; }
        @Override public int sourceOrder() { return 1; }
        // Only one block stands for the bank, or the grid would count its energy once for each of them.
        @Override public @Nullable EnergyPort source() { return leads() ? sides[6] : null; }
        @Override public double wants() { return leads() ? pool().wants() * PowerGrid.WATTS_PER_FE.get() : 0; }
        @Override public void powered(double watts) {
            pool().deliver(wholeFe(watts));
        }
        @Override public List<NetDevice> powerLinks() {
            List<NetDevice> out = new ArrayList<>();
            BankPool own = pool();
            BankEntity first = own.leader();
            if (first == BankEntity.this) for (BankEntity b : own.blocks) { if (b != first && b.device.id() != 0) out.add(b.device); }
            else if (first != null) out.add(first.device);
            for (EnergyStore s : beside()) if (!(s instanceof BankEntity b) || b.pool() != own) out.add(s.cell());
            return out;
        }
    };

    /** The game tells kinds of block entities apart by their classes, so each tier has one. */
    public static final class Basic extends BankEntity { public Basic() { this(BlockPos.ORIGIN, null); } Basic(BlockPos pos, @Nullable IBlockState state) { super(BankTier.BASIC, pos, state); } }
    public static final class Advanced extends BankEntity { public Advanced() { this(BlockPos.ORIGIN, null); } Advanced(BlockPos pos, @Nullable IBlockState state) { super(BankTier.ADVANCED, pos, state); } }

    private BankEntity(BankTier tier, BlockPos pos, @Nullable IBlockState state) {
        super((tier == BankTier.BASIC ? Energy.BANK_TYPE : Energy.ADVANCED_BANK_TYPE).get(), pos, state);
        this.tier = tier;
        Arrays.fill(gave, -BankPool.GAVE);
        for (int i = 0; i < sides.length; i++) sides[i] = side(i);
    }

    /** The bank as something at one side meets it. The last one is for whoever names no side. */
    private EnergyPort side(int i) {
        return new EnergyPort() {
            @Override public long stored() { return pool().stored(); }
            @Override public long capacity() { return pool().capacity(); }
            @Override public long insert(long amount, boolean commit) {
                long n = pool().insert(amount, commit);
                if (commit && n > 0 && i < gave.length) gave[i] = time();
                return n;
            }
            @Override public long extract(long amount, boolean commit) { return pool().extract(amount, commit, false); }
            @Override public Held held() { return pool().held; }
        };
    }

    BankTier tier() { return tier; }
    @Override protected NetDevice device() { return device; }
    @Override public Buffer energy() { return whole; }
    @Override long[] stake() { return pool().blocks.getFirst() == this ? new long[] {pool().stored(), pool().capacity()} : new long[2]; }
    @Override public EnergyPort energyAt(@Nullable EnumFacing side) { return sides[side == null ? 6 : side.ordinal()]; }

    // ------------------------------------------------------------------ the pool
    BankPool pool() { return pool == null ? BankPool.around(this) : pool; }
    /** Blocks that work as one with this. */
    public int joined() { return pool().blocks.size(); }
    /** The same kind of bank on its six sides. */
    List<BankEntity> touching() {
        List<BankEntity> out = new ArrayList<>(6);
        if (world != null && !world.isRemote && !leaving) for (EnumFacing d : EnumFacing.values()) {
            BlockPos at = getPos().offset(d);
            if (world.isBlockLoaded(at) && world.getTileEntity(at) instanceof BankEntity b && b.tier == tier && !b.isInvalid() && !b.leaving) out.add(b);
        }
        return out;
    }
    private void leave() { if (pool != null) pool.dissolve(); }
    /** This block is new here, so the pools it touches may have to be joined through it. */
    private void regroup() {
        BankPool own = pool;
        for (BankEntity b : touching()) if (b.pool != null && b.pool != own) { leave(); b.leave(); }
    }
    void give(long fe) {
        if (share == fe) return;
        share = fe;
        markDirty();
    }

    Cell at() { return new Cell(getPos().getX(), getPos().getY(), getPos().getZ()); }
    long time() { return world == null ? 0 : world.getTotalWorldTime(); }
    long gave(EnumFacing side) { return gave[side.ordinal()]; }
    boolean signalled() { return world != null && world.isBlockPowered(getPos()); }
    Platform.Neighbour neighbour(WorldServer level, EnumFacing side) {
        int i = side.ordinal();
        if (around[i] == null) around[i] = Platform.GET.neighbour(level, getPos().offset(side), side.getOpposite());
        return around[i];
    }
    void neighbourChanged() { if (pool != null) pool.neighboursChanged(); }

    @Override public void serverTick(WorldServer level) {
        if (!arrived) { arrived = true; regroup(); }
        pool().tick(level);
    }
    @Override public void invalidate() { leave(); leaving = true; super.invalidate(); }
    @Override public void validate() { leaving = false; arrived = false; super.validate(); }
    @Override protected void breaking(WorldServer level) { leave(); leaving = true; }

    // ------------------------------------------------------------------ the look
    /** The window on each side that has part of one, as seen from this block. */
    public Map<Side, Pane> panes() { return panes; }
    /** How many of its rows are under the level, as {@link Windows#lit} says it. */
    public int lit() { return lit; }

    void show(Map<Side, Pane> now, int rows) {
        // The level of a block without a window is nothing that anybody could see.
        int seen = now.isEmpty() ? 0 : rows;
        if (now.equals(panes) && seen == lit) return;
        panes = Map.copyOf(now);
        lit = seen;
        sync();
    }

    // ------------------------------------------------------------------ the sound
    int humming() { return hum; }
    void humming(int step) {
        if (step == hum) return;
        hum = step;
        sync();
    }
    @Override public void hum(Audible.Voices out) { if (hum > 0) out.add(Sounds.POWER_LOOP, Hums.load(hum)); }

    // ------------------------------------------------------------------ saving
    @Override protected void saveLook(ValueOutput out) {
        out.putInt("hum", hum);
        if (panes.isEmpty()) return;
        int[] all = new int[Windows.SIDES.size() * PANE];
        // An empty area stands for a side without a window.
        for (int i = 0; i < Windows.SIDES.size(); i++) {
            Pane p = panes.get(Windows.SIDES.get(i));
            if (p == null) continue;
            all[i * PANE] = p.left(); all[i * PANE + 1] = p.bottom(); all[i * PANE + 2] = p.right(); all[i * PANE + 3] = p.top();
        }
        out.putIntArray("windows", all);
        out.putInt("lit", lit);
    }
    @Override protected void loadLook(ValueInput in) {
        // A command may load new data into a bank that is in use, and the pool must not write over that.
        leave();
        Map<Side, Pane> read = new EnumMap<>(Side.class);
        int[] all = in.getIntArray("windows").orElse(new int[0]);
        if (all.length == Windows.SIDES.size() * PANE) for (int i = 0; i < Windows.SIDES.size(); i++) {
            int[] p = Arrays.copyOfRange(all, i * PANE, (i + 1) * PANE);
            if (p[2] > p[0]) read.put(Windows.SIDES.get(i), new Pane(p[0], p[1], p[2], p[3]));
        }
        boolean other = !read.equals(panes);
        panes = Map.copyOf(read);
        lit = in.getIntOr("lit", 0);
        hum = in.getIntOr("hum", 0);
        // The windows are part of the chunk. The level is not, so a change to it alone rebuilds nothing.
        if (other && world != null && world.isRemote) world.notifyBlockUpdate(getPos(), getBlockState(), getBlockState(), 8);
    }
    @Override protected void beforeSave() { if (pool != null) pool.settle(); }
    @Override protected void save(ValueOutput out) {
        out.putLong("energy", share);
        out.storeNullable("bank", BankSettings.CODEC, settings);
    }
    @Override protected void load(ValueInput in) {
        share = brought = Math.max(0, in.getLongOr("energy", 0));
        settings = in.read("bank", BankSettings.CODEC).orElse(null);
    }

    @Override protected void applyImplicitComponents(DataComponentInput components) {
        super.applyImplicitComponents(components);
        long charge = components.getOrDefault(Energy.CHARGE.get(), 0L);
        if (charge == brought) return;
        // Added to what it has, because a pipe beside it may already have made it part of the bank there.
        leave();
        give(share + charge - brought);
        brought = charge;
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        beforeSave();
        if (share > 0) components.set(Energy.CHARGE.get(), share);
    }

    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new BankMenu(id, inventory, this); }
}
