package dev.siliconics.tank;

import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.storage.Store;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.DataComponentInput;
import dev.siliconics.mc.DataComponentMap;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.Fluids;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.SoundEvents;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.GraphCodecs;
import dev.siliconics.network.Mount;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.overlay.Look;
import dev.siliconics.overlay.Overlay;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** One block of a tank. What it holds is its share of a {@link Pool}, and only up to date while it is in none or that has settled. */
public final class TankEntity extends MachineEntity implements MenuProvider, Faces.Tank, Overlay {
    /** Steps of the level that clients are told about. */
    public static final int STEPS = 32;

    private final Port device = new Port();
    private final Tap store = new Tap();
    @Nullable Pool pool;
    @Nullable ResKey fluid;
    long amount;
    private int shown;

    /** For the game, which makes one this way when it reads a chunk. */
    public TankEntity() { this(BlockPos.ORIGIN, null); }
    TankEntity(BlockPos pos, @Nullable IBlockState state) { super(Tanks.TYPE.get(), pos, state); }

    private final class Port extends NetDevice {
        Port() { super(TankEntity.this, 0); }
        @Override public String kind() { return getBlockState().getBlock().getTranslationKey(); }
        @Override public void attached() { regroup(); }
        @Override public List<Mount> mounts() {
            // Only the first tank of a pool in each network offers it, or the network would count its fluid twice.
            boolean first = cabled();
            if (first) for (TankEntity t : pool().tanks) {
                if (t.network() != network() || !t.cabled()) continue;
                first = t == TankEntity.this;
                break;
            }
            if (first || pool != null) pool().tap(TankEntity.this, first);
            return first ? List.of(new Mount(this, store, 0, 0, key -> true, 0, false)) : List.of();
        }
        @Override public boolean open(EntityPlayerMP player) { return TankEntity.this.open(player); }
    }

    /** The pool as a store of the network that the cable of this tank leads to. */
    private final class Tap implements Store {
        @Override public long insert(ResKey key, long n, boolean commit) { return pool().insert(key, n, commit, network()); }
        @Override public long extract(ResKey key, long n, boolean commit) { return pool().extract(key, n, commit, network()); }
        @Override public long count(ResKey key) { return key.equals(pool().fluid()) ? pool().stored() : 0; }
        @Override public long usedKb() { return pool().stored() * unitKb(); }
        @Override public long capacityKb() { return pool().capacity() * unitKb(); }
        private long unitKb() { return (pool().fluid() instanceof ResKey key ? key : water()).unitKb(); }
        @Override public long opsPerTick() { return Tanks.RATE.get(); }
        @Override public void each(BiConsumer<ResKey, Long> seen) { if (pool().fluid() instanceof ResKey key) seen.accept(key, pool().stored()); }
        @Override public boolean online() { return !isInvalid(); }
    }
    private ResKey water() { return Objects.requireNonNull(Keys.in(Levels.registryAccess(world)).of(Fluids.WATER, DataComponentPatch.EMPTY)); }

    @Override protected NetDevice device() { return device; }
    public NetDevice cell() { return device; }
    @Nullable Network network() { return device.network(); }
    private boolean cabled() { return device.id() != 0 && !device.networks().graph().runsOf(device.id()).isEmpty(); }
    void mountsChanged() { device.changed(); }

    // ------------------------------------------------------------------ the pool
    Pool pool() { return pool == null ? Pool.around(this) : pool; }
    List<TankEntity> beside() {
        List<TankEntity> out = new ArrayList<>(6);
        // A window that is still open on a broken tank asks once more. Its fluid went with the item, so it must not pool with the rest.
        if (world != null && !isInvalid()) for (EnumFacing d : EnumFacing.values()) {
            BlockPos at = getPos().offset(d);
            if (world.isBlockLoaded(at) && world.getTileEntity(at) instanceof TankEntity t && !t.isInvalid()) out.add(t);
        }
        return out;
    }
    private void leave() { if (pool != null) pool.dissolve(); }
    /** This tank is new here, so the pools it touches may have to be joined through it. */
    private void regroup() {
        Pool own = pool;
        for (TankEntity t : beside()) if (t.pool != null && t.pool != own) { leave(); t.leave(); }
        settleSoon();
    }
    void give(@Nullable ResKey key, long n) {
        ResKey next = n > 0 ? key : null;
        boolean other = !Objects.equals(next, fluid);
        if (n == amount && !other) return;
        fluid = next;
        amount = n;
        int height = height(n);
        if (other || height != shown) { shown = height; sync(); } else markDirty();
    }
    /** A drop shows, and only a full tank looks full. */
    private static int height(long n) { return n <= 0 ? 0 : (int) Math.clamp(n * STEPS / Tanks.CAPACITY.get(), 1, STEPS); }
    void settleSoon() { if (world instanceof WorldServer server) Levels.scheduleTick(server, getPos(), getBlockState().getBlock(), Pool.SETTLE); }

    @Override public void invalidate() { leave(); super.invalidate(); }
    @Override protected void breaking(WorldServer level) {
        leave();
        // What is left of the tank may have to find a new level.
        for (TankEntity t : beside()) t.settleSoon();
    }

    // ------------------------------------------------------------------ for everyone else
    @Override public @Nullable ResKey fluid() { return pool().fluid(); }
    @Override public long stored() { return pool().stored(); }
    @Override public long capacity() { return pool().capacity(); }
    @Override public long insert(ResKey key, long n, boolean commit) { return pool().insert(key, n, commit, null); }
    @Override public long extract(ResKey key, long n, boolean commit) { return pool().extract(key, n, commit, null); }
    public int joined() { return pool().tanks.size(); }

    /** Whether a tank takes this in: any fluid, and any chemical that is not radioactive. */
    static boolean holds(ResKey key) { return key.kind() == ResKey.Kind.FLUID || key.kind() == ResKey.Kind.GAS && Platform.GET.chemicals().keeps(key); }

    /** Client side: what to draw in this block, and how many of {@link #STEPS} it is full. */
    public @Nullable ResKey shownKey() { return fluid; }
    public int shown() { return shown; }

    private static ItemStack one(ItemStack stack) { return Stacks.copyWithCount(stack, 1); }
    static boolean container(ItemStack stack) {
        return !stack.isEmpty() && (Platform.GET.drain(one(stack)) != null || Platform.GET.fill(one(stack), Fluids.WATER, DataComponentPatch.EMPTY, 1_000) != null);
    }
    /** Empties one of these into the tank or fills it from there. Returns what it becomes, or null if neither works. */
    public @Nullable ItemStack use(ItemStack stack) {
        Platform.Drained held = Platform.GET.drain(one(stack));
        if (held != null) {
            ResKey key = Keys.in(Levels.registryAccess(world)).of(held.fluid(), held.patch());
            if (key == null || insert(key, held.amount(), false) < held.amount()) return null;
            insert(key, held.amount(), true);
            Levels.playSound(world, null, getPos(), held.fluid() == Fluids.LAVA ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY, SoundCategory.BLOCKS, 1, 1);
            return held.left();
        }
        ResKey key = fluid();
        Fluid in = key == null ? null : Keys.fluid(key);
        DataComponentPatch patch = key == null ? null : Keys.in(Levels.registryAccess(world)).patch(key);
        Platform.Filled full = in == null || patch == null ? null : Platform.GET.fill(one(stack), in, patch, stored());
        if (full == null) return null;
        extract(key, full.amount(), true);
        Levels.playSound(world, null, getPos(), in == Fluids.LAVA ? SoundEvents.BUCKET_FILL_LAVA : SoundEvents.BUCKET_FILL, SoundCategory.BLOCKS, 1, 1);
        return full.result();
    }

    @Override public void lines(Look look, Consumer<Component> out) {
        Pool p = pool();
        out.accept(p.fluid() == null ? Text.of("tank.empty_of", TankItem.buckets(p.capacity()))
                : Text.of("tank.held", Keys.in(Levels.registryAccess(world)).name(p.fluid()), TankItem.buckets(p.stored()), TankItem.buckets(p.capacity())));
        if (p.tanks.size() > 1) out.accept(Text.of("tank.joined", Text.count(p.tanks.size())));
    }

    // ------------------------------------------------------------------ saving
    @Override protected void saveLook(ValueOutput out) {
        if (fluid == null) return;
        out.store("fluid", GraphCodecs.KEY, fluid);
        out.putInt("level", shown);
    }
    @Override protected void loadLook(ValueInput in) {
        // A command may load new data into a tank that is in use, and the pool must not write over that.
        leave();
        fluid = in.read("fluid", GraphCodecs.KEY).orElse(null);
        shown = fluid == null ? 0 : in.getIntOr("level", 0);
    }
    @Override protected void beforeSave() { if (pool != null) pool.settle(); }
    @Override protected void save(ValueOutput out) { out.putLong("amount", amount); }
    @Override protected void load(ValueInput in) {
        amount = fluid == null ? 0 : Math.max(0, in.getLongOr("amount", 0));
        if (amount == 0) fluid = null;
        shown = height(amount);
    }

    @Override protected void applyImplicitComponents(DataComponentInput components) {
        super.applyImplicitComponents(components);
        Tanks.Held held = components.get(Tanks.HELD.get());
        if (held == null || held.fluid().kind() == ResKey.Kind.ITEM || held.amount() <= 0) return;
        leave();
        give(held.fluid(), held.amount());
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        beforeSave();
        if (fluid != null && amount > 0) components.set(Tanks.HELD.get(), new Tanks.Held(fluid, amount));
    }

    @Override public Component title() { return device.name(); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new TankMenu(id, inventory, this); }
}
