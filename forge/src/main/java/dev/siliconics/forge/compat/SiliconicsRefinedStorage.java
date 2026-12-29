package dev.siliconics.forge.compat;

import com.raoulvdberge.refinedstorage.api.network.INetwork;
import com.raoulvdberge.refinedstorage.api.network.node.INetworkNode;
import com.raoulvdberge.refinedstorage.api.network.node.INetworkNodeProxy;
import com.raoulvdberge.refinedstorage.api.storage.AccessType;
import com.raoulvdberge.refinedstorage.api.storage.IStorage;
import com.raoulvdberge.refinedstorage.api.storage.IStorageCache;
import com.raoulvdberge.refinedstorage.api.storage.StorageType;
import com.raoulvdberge.refinedstorage.api.storage.externalstorage.IExternalStorageContext;
import com.raoulvdberge.refinedstorage.api.storage.externalstorage.IExternalStorageProvider;
import com.raoulvdberge.refinedstorage.api.storage.externalstorage.IStorageExternal;
import com.raoulvdberge.refinedstorage.api.util.Action;
import com.raoulvdberge.refinedstorage.api.util.IComparer;
import com.raoulvdberge.refinedstorage.apiimpl.API;
import com.raoulvdberge.refinedstorage.apiimpl.network.node.NetworkNodeFluidInterface;
import com.raoulvdberge.refinedstorage.apiimpl.network.node.NetworkNodeInterface;
import com.raoulvdberge.refinedstorage.capability.CapabilityNetworkNodeProxy;
import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.forge.FluidStacks;
import dev.siliconics.forge.StorageNetworks;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

/** Whole-network storage through an Interface without settings, or through a plate with an Access card. */
public final class SiliconicsRefinedStorage implements StorageNetworks {
    private static final int EXACT = IComparer.COMPARE_DAMAGE | IComparer.COMPARE_NBT;
    /** Above 0 while we move something in or out of a network of Refined Storage, whose view of our plates must then stay shut. */
    private static int moving;

    private SiliconicsRefinedStorage() {}

    public static void install() {
        StorageNetworks.ALL.add(new SiliconicsRefinedStorage());
        API.instance().addExternalStorageProvider(StorageType.ITEM, new Provider<ItemStack>(false));
        API.instance().addExternalStorageProvider(StorageType.FLUID, new Provider<FluidStack>(true));
    }

    /** What a stack is worth to both sides. Refined Storage counts in whole numbers up to about two billion. */
    private static @Nullable ResKey key(Object stack) {
        Keys keys = Keys.in(RegistryAccess.GAME);
        return stack instanceof ItemStack item ? keys.of(item) : FluidStacks.key(keys, (FluidStack) stack);
    }
    private static @Nullable Object stack(ResKey key, long amount) {
        Keys keys = Keys.in(RegistryAccess.GAME);
        int n = (int) Math.min(Integer.MAX_VALUE, amount);
        if (key.kind() == ResKey.Kind.FLUID) return FluidStacks.of(keys, key, n);
        ItemStack item = keys.stack(key, 1);
        if (item.isEmpty() || n <= 0) return null;
        item.setCount(n);
        return item;
    }
    private static int size(@Nullable Object stack) { return stack == null ? 0 : stack instanceof ItemStack item ? item.getCount() : ((FluidStack) stack).amount; }

    // ------------------------------------------------------------------ their network
    @Override public Link link(WorldServer level, BlockPos pos, EnumFacing side) {
        ResourcePort items = new Port(level, pos, side, ResKey.Kind.ITEM), fluids = new Port(level, pos, side, ResKey.Kind.FLUID);
        return new Link() {
            @Override public @Nullable ResourcePort items() { return network(level, pos, side) == null ? null : items; }
            @Override public @Nullable ResourcePort fluids() { return network(level, pos, side) == null ? null : fluids; }
        };
    }
    private static @Nullable INetwork network(WorldServer level, BlockPos pos, EnumFacing side) {
        TileEntity block = level.isBlockLoaded(pos) ? level.getTileEntity(pos) : null;
        INetworkNodeProxy<?> proxy = block == null ? null : block.getCapability(CapabilityNetworkNodeProxy.NETWORK_NODE_PROXY_CAPABILITY, side);
        INetworkNode node = proxy == null ? null : proxy.getNode();
        boolean plain = node instanceof NetworkNodeInterface items ? empty(items.getExportFilterItems()) : node instanceof NetworkNodeFluidInterface fluids && fluids.getOut().isEmpty();
        return plain && node.canUpdate() && node.getNetwork() != null && node.getNetwork().canRun() ? node.getNetwork() : null;
    }
    private static boolean empty(IItemHandler filter) {
        for (int i = 0; i < filter.getSlots(); i++) if (!filter.getStackInSlot(i).isEmpty()) return false;
        return true;
    }

    private static final class Port extends NetworkPort {
        private final Supplier<@Nullable INetwork> network;
        private final WorldServer level;
        private Map<ResKey, Long> amounts = Map.of();
        private long listed = -1;

        Port(WorldServer level, BlockPos pos, EnumFacing side, ResKey.Kind kind) {
            super(level, pos, kind);
            this.level = level;
            network = () -> network(level, pos, side);
        }
        @Override public @Nullable Object source() { return network.get() instanceof INetwork n ? List.of(n, kind) : null; }

        @Override long change(ResKey key, long amount, boolean in, boolean commit) {
            INetwork n = network.get();
            Object what = n == null ? null : stack(key, 1);
            if (what == null) return 0;
            int most = (int) Math.min(Integer.MAX_VALUE, amount);
            Action action = commit ? Action.PERFORM : Action.SIMULATE;
            moving++;
            try {
                int got = size(what instanceof ItemStack item ? in ? n.insertItem(item, most, action) : n.extractItem(item, most, EXACT, action, s -> !(s instanceof Plate))
                        : in ? n.insertFluid((FluidStack) what, most, action) : n.extractFluid((FluidStack) what, most, EXACT, action, s -> !(s instanceof Plate)));
                return in ? most - got : got;
            } finally {
                moving--;
                if (commit) listed = -1;
            }
        }

        /** Its list, once a tick unless something moved, without what it only sees through our own plates. */
        private Map<ResKey, Long> list() {
            long tick = level.getTotalWorldTime();
            if (listed != tick) {
                listed = tick;
                Map<ResKey, Long> now = new HashMap<>();
                INetwork n = network.get();
                if (n != null) {
                    IStorageCache<?> cache = kind == ResKey.Kind.ITEM ? n.getItemStorageCache() : n.getFluidStorageCache();
                    for (Object one : cache.getList().getStacks()) if (key(one) instanceof ResKey key) now.merge(key, (long) size(one), Long::sum);
                    for (IStorage<?> one : cache.getStorages()) if (one instanceof Plate<?> plate) plate.known.forEach((key, amount) -> now.computeIfPresent(key, (k, all) -> all > amount ? all - amount : null));
                }
                amounts = now;
            }
            return amounts;
        }
        @Override public void each(BiConsumer<ResKey, Long> seen) { list().forEach(seen); }
        @Override public long count(ResKey key) { return list().getOrDefault(key, 0L); }
    }

    // ------------------------------------------------------------------ our plates
    /** Before the one that reads Forge's handlers, which would only show a part of the network. */
    private record Provider<T>(boolean fluid) implements IExternalStorageProvider<T> {
        @Override public boolean canProvide(TileEntity block, EnumFacing towards) { return access(block, towards.getOpposite(), fluid) != null; }
        @Override public IStorageExternal<T> provide(IExternalStorageContext context, Supplier<TileEntity> block, EnumFacing towards) { return new Plate<>(context, () -> access(block.get(), towards.getOpposite(), fluid), fluid); }
        @Override public int getPriority() { return 100; }
    }
    private static Faces.@Nullable Access access(@Nullable TileEntity block, EnumFacing side, boolean fluid) {
        // With a machine card on the plate it takes results, which Refined Storage finds by Forge's handlers.
        if (!(block instanceof Faces.Accesses a) || block instanceof Faces.Intakes i && i.intakeAt(side) != null) return null;
        Faces.Access access = a.accessAt(side, fluid);
        return access == null ? null : access.own();
    }

    @SuppressWarnings("unchecked")
    private static final class Plate<T> implements IStorageExternal<T> {
        private final IExternalStorageContext context;
        private final Supplier<Faces.@Nullable Access> access;
        private final boolean fluid;
        /** What the list of the network has of this plate. */
        private Map<ResKey, Long> known = new HashMap<>();
        private @Nullable Object state;

        Plate(IExternalStorageContext context, Supplier<Faces.@Nullable Access> access, boolean fluid) {
            this.context = context;
            this.access = access;
            this.fluid = fluid;
        }

        private Map<ResKey, Long> read() {
            Map<ResKey, Long> now = new HashMap<>();
            Faces.Access from = access.get();
            if (from != null) from.each((key, n) -> { if (n > 0) now.merge(key, Math.min(Integer.MAX_VALUE, n), (a, b) -> Math.min(Integer.MAX_VALUE, a + b)); });
            state = from == null ? null : from.state();
            return now;
        }
        /** The network asks for this when it makes its list anew, so from then on it knows what is read here. */
        @Override public Collection<T> getStacks() {
            Faces.Access from = access.get();
            // Asked from within our own network, which is the one that wants to know what is there besides us.
            known = from != null && from.asking() ? new HashMap<>() : read();
            List<T> out = new ArrayList<>();
            known.forEach((key, n) -> { if (stack(key, n) instanceof Object one) out.add((T) one); });
            return out;
        }
        @Override public void update(INetwork network) {
            Faces.Access from = access.get();
            if (getAccessType() == AccessType.INSERT || from != null && (from.asking() || from.state() instanceof Object now && now.equals(state))) return;
            Map<ResKey, Long> before = known;
            known = read();
            IStorageCache<T> cache = (IStorageCache<T>) (fluid ? network.getFluidStorageCache() : network.getItemStorageCache());
            boolean changed = false;
            for (var one : known.entrySet()) changed |= change(cache, one.getKey(), one.getValue() - before.getOrDefault(one.getKey(), 0L));
            for (var one : before.entrySet()) if (!known.containsKey(one.getKey())) changed |= change(cache, one.getKey(), -one.getValue());
            if (changed) cache.flush();
        }
        private static <T> boolean change(IStorageCache<T> cache, ResKey key, long by) {
            Object one = by == 0 ? null : stack(key, Math.abs(by));
            if (one == null) return false;
            if (by > 0) cache.add((T) one, (int) by, false, true);
            else cache.remove((T) one, (int) -by, true);
            return true;
        }

        private int move(T what, int size, boolean in, Action action) {
            Faces.Access to = moving > 0 || size <= 0 ? null : access.get();
            ResKey key = to == null || to.asking() ? null : key(what instanceof ItemStack item && item.isEmpty() ? ItemStack.EMPTY : what);
            int n = key == null ? 0 : (int) Math.min(size, to.can(key, size, in));
            if (n > 0 && action == Action.PERFORM) {
                to.hold(key, n, in);
                to.move(key, n, in);
            }
            return Math.max(0, n);
        }
        private @Nullable T sized(T what, int n) {
            if (n <= 0) return null;
            if (what instanceof ItemStack item) {
                ItemStack out = item.copy();
                out.setCount(n);
                return (T) out;
            }
            FluidStack out = ((FluidStack) what).copy();
            out.amount = n;
            return (T) out;
        }
        @Override public @Nullable T insert(T what, int size, Action action) {
            boolean accepts = what instanceof ItemStack item ? context.acceptsItem(item) : context.acceptsFluid((FluidStack) what);
            return sized(what, size - (accepts ? move(what, size, true, action) : 0));
        }
        @Override public @Nullable T extract(T what, int size, int flags, Action action) {
            // Without a wish to match the data, any item of the kind will do.
            int left = size;
            T out = null;
            for (ResKey key : List.copyOf(known.keySet())) {
                if (left <= 0) break;
                Object one = stack(key, 1);
                boolean fits = one instanceof ItemStack item ? API.instance().getComparer().isEqual(item, (ItemStack) what, flags) : one instanceof FluidStack f && API.instance().getComparer().isEqual(f, (FluidStack) what, flags);
                if (!fits || out != null && !key.equals(key(out))) continue;
                int got = move((T) one, left, false, action);
                left -= got;
                if (got > 0) out = sized((T) one, size - left);
            }
            return out;
        }

        @Override public int getStored() { return (int) Math.min(Integer.MAX_VALUE, known.values().stream().mapToLong(Long::longValue).sum()); }
        /** There is no fixed size to a network of ours. */
        @Override public int getCapacity() { return Integer.MAX_VALUE; }
        @Override public int getPriority() { return context.getPriority(); }
        @Override public AccessType getAccessType() { return context.getAccessType(); }
        @Override public int getCacheDelta(int before, int size, @Nullable T remainder) { return getAccessType() == AccessType.INSERT ? 0 : size - size(remainder); }
    }
}
