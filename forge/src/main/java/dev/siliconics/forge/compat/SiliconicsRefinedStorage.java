package dev.siliconics.forge.compat;

import com.refinedmods.refinedstorage.api.network.INetwork;
import com.refinedmods.refinedstorage.api.network.node.INetworkNode;
import com.refinedmods.refinedstorage.api.network.node.INetworkNodeProxy;
import com.refinedmods.refinedstorage.api.storage.AccessType;
import com.refinedmods.refinedstorage.api.storage.StorageType;
import com.refinedmods.refinedstorage.api.storage.cache.IStorageCache;
import com.refinedmods.refinedstorage.api.storage.cache.InvalidateCause;
import com.refinedmods.refinedstorage.api.storage.externalstorage.IExternalStorage;
import com.refinedmods.refinedstorage.api.storage.externalstorage.IExternalStorageContext;
import com.refinedmods.refinedstorage.api.storage.externalstorage.IExternalStorageProvider;
import com.refinedmods.refinedstorage.api.util.Action;
import com.refinedmods.refinedstorage.api.util.IComparer;
import com.refinedmods.refinedstorage.apiimpl.API;
import com.refinedmods.refinedstorage.apiimpl.network.node.FluidInterfaceNetworkNode;
import com.refinedmods.refinedstorage.apiimpl.network.node.InterfaceNetworkNode;
import com.refinedmods.refinedstorage.apiimpl.storage.cache.FluidStorageCache;
import com.refinedmods.refinedstorage.apiimpl.storage.cache.ItemStorageCache;
import com.refinedmods.refinedstorage.apiimpl.storage.externalstorage.FluidExternalStorageProvider;
import com.refinedmods.refinedstorage.apiimpl.storage.externalstorage.ItemExternalStorageProvider;
import dev.siliconics.Keys;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.core.ResKey;
import dev.siliconics.forge.Caps;
import dev.siliconics.forge.StorageNetworks;
import dev.siliconics.mc.DataComponentPatch;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

/** Whole-network storage through an unconfigured Interface, of items or of fluids, or an Access plate. */
@SuppressWarnings("rawtypes")
public final class SiliconicsRefinedStorage implements StorageNetworks {
    private static final Capability<INetworkNodeProxy> NODE = CapabilityManager.get(new CapabilityToken<>() {});
    /** Refined Storage keeps one provider for each priority and drops a second one, so this is a number that no other mod is likely to use. */
    private static final int PRIORITY = 74_611;
    /** Whether a network of ours is asking Refined Storage right now. */
    static boolean ours;

    private SiliconicsRefinedStorage() {}

    public static void install() {
        StorageNetworks.ALL.add(new SiliconicsRefinedStorage());
        API.instance().addExternalStorageProvider(StorageType.ITEM, new Plates<>(new ItemExternalStorageProvider(), Items::new));
        API.instance().addExternalStorageProvider(StorageType.FLUID, new Plates<>(new FluidExternalStorageProvider(), Fluids::new));
    }

    // ------------------------------------------------------------------ their network for us
    @Override public Link link(ServerLevel level, BlockPos pos, Direction side) {
        var watch = new Caps.Watch<>(level, pos, NODE, side);
        Keys keys = Keys.in(level.registryAccess());
        return new Link() {
            private @Nullable INetworkNode node() {
                INetworkNodeProxy<?> proxy = watch.get();
                INetworkNode node = proxy == null ? null : proxy.getNode();
                return node != null && plain(node) ? node : null;
            }
            private @Nullable INetwork network() {
                INetworkNode node = node();
                INetwork network = node == null || !node.isActive() ? null : node.getNetwork();
                return network != null && network.canRun() ? network : null;
            }

            private final ResourcePort items = new RefinedStoragePort<>(level, pos, this::network, new Items(keys));
            private final ResourcePort fluids = new RefinedStoragePort<>(level, pos, this::network, new Fluids(keys));
            @Override public @Nullable ResourcePort items() { return node() == null ? null : items; }
            @Override public @Nullable ResourcePort fluids() { return node() == null ? null : fluids; }
        };
    }

    /** An Interface that was told to keep something ready shows just that, as a chest would. */
    private static boolean plain(INetworkNode node) {
        if (node instanceof FluidInterfaceNetworkNode f) return f.getOut().isEmpty();
        if (!(node instanceof InterfaceNetworkNode i)) return false;
        for (int slot = 0; slot < i.getExportFilterItems().getSlots(); slot++) if (!i.getExportFilterItems().getStackInSlot(slot).isEmpty()) return false;
        return true;
    }

    /** Refined Storage does the same for items and for fluids, with other calls for each. */
    interface Things<T> {
        ResKey.Kind kind();
        T none();
        @Nullable ResKey name(T thing);
        /** Null for what this game does not know. */
        @Nullable T make(ResKey key, int amount);
        T sized(T thing, int amount);
        int amount(T thing);
        boolean same(T a, T b, int flags);
        boolean accepts(IExternalStorageContext context, T thing);
        IStorageCache<T> cache(INetwork network);
        long insert(INetwork network, T thing, int amount, boolean commit);
        long extract(INetwork network, T thing, int amount, boolean commit);
        /** Has Refined Storage read all its storages again, once it is not in the middle of something. */
        void reread(INetwork network);
    }

    private record Items(Keys keys) implements Things<ItemStack> {
        @Override public ResKey.Kind kind() { return ResKey.Kind.ITEM; }
        @Override public ItemStack none() { return ItemStack.EMPTY; }
        @Override public @Nullable ResKey name(ItemStack thing) { return keys.of(thing); }
        @Override public @Nullable ItemStack make(ResKey key, int amount) {
            ItemStack stack = keys.stack(key, amount);
            return stack.isEmpty() ? null : stack;
        }
        @Override public ItemStack sized(ItemStack thing, int amount) { return amount <= 0 ? ItemStack.EMPTY : thing.copyWithCount(amount); }
        @Override public int amount(ItemStack thing) { return thing.getCount(); }
        @Override public boolean same(ItemStack a, ItemStack b, int flags) { return API.instance().getComparer().isEqual(a, b, flags); }
        @Override public boolean accepts(IExternalStorageContext context, ItemStack thing) { return context.acceptsItem(thing); }
        @Override public IStorageCache<ItemStack> cache(INetwork network) { return network.getItemStorageCache(); }
        @Override public long insert(INetwork network, ItemStack thing, int amount, boolean commit) {
            return amount - network.insertItem(thing, amount, commit ? Action.PERFORM : Action.SIMULATE).getCount();
        }
        @Override public long extract(INetwork network, ItemStack thing, int amount, boolean commit) {
            return network.extractItem(thing, amount, IComparer.COMPARE_NBT, commit ? Action.PERFORM : Action.SIMULATE).getCount();
        }
        @Override public void reread(INetwork network) { network.getNodeGraph().runActionWhenPossible(ItemStorageCache.INVALIDATE_ACTION.apply(InvalidateCause.DEVICE_CONFIGURATION_CHANGED)); }
    }

    private record Fluids(Keys keys) implements Things<FluidStack> {
        @Override public ResKey.Kind kind() { return ResKey.Kind.FLUID; }
        @Override public FluidStack none() { return FluidStack.EMPTY; }
        @Override public @Nullable ResKey name(FluidStack thing) { return thing.isEmpty() ? null : keys.of(thing.getFluid(), DataComponentPatch.ofTag(thing.getTag())); }
        @Override public @Nullable FluidStack make(ResKey key, int amount) {
            Fluid fluid = Keys.fluid(key);
            DataComponentPatch patch = fluid == null ? null : keys.patch(key);
            return patch == null ? null : new FluidStack(fluid, amount, patch.tag());
        }
        @Override public FluidStack sized(FluidStack thing, int amount) { return amount <= 0 ? FluidStack.EMPTY : new FluidStack(thing, amount); }
        @Override public int amount(FluidStack thing) { return thing.getAmount(); }
        @Override public boolean same(FluidStack a, FluidStack b, int flags) { return API.instance().getComparer().isEqual(a, b, flags); }
        @Override public boolean accepts(IExternalStorageContext context, FluidStack thing) { return context.acceptsFluid(thing); }
        @Override public IStorageCache<FluidStack> cache(INetwork network) { return network.getFluidStorageCache(); }
        @Override public long insert(INetwork network, FluidStack thing, int amount, boolean commit) {
            return amount - network.insertFluid(thing, amount, commit ? Action.PERFORM : Action.SIMULATE).getAmount();
        }
        @Override public long extract(INetwork network, FluidStack thing, int amount, boolean commit) {
            return network.extractFluid(thing, amount, IComparer.COMPARE_NBT, commit ? Action.PERFORM : Action.SIMULATE).getAmount();
        }
        @Override public void reread(INetwork network) { network.getNodeGraph().runActionWhenPossible(FluidStorageCache.INVALIDATE_ACTION.apply(InvalidateCause.DEVICE_CONFIGURATION_CHANGED)); }
    }

    // ------------------------------------------------------------------ our network for them
    /** Answers for every cable of ours, whatever is on it: Refined Storage asks only once, and a card may be put in later. */
    private record Plates<T>(IExternalStorageProvider<T> plain, java.util.function.Function<Keys, Things<T>> things) implements IExternalStorageProvider<T> {
        @Override public boolean canProvide(BlockEntity entity, Direction direction) { return entity instanceof CableEntity && entity.getLevel() instanceof ServerLevel; }
        @Override public IExternalStorage<T> provide(IExternalStorageContext context, BlockEntity entity, Direction direction) {
            ServerLevel level = (ServerLevel) entity.getLevel();
            return new PlateStorage<>(level, entity.getBlockPos(), direction.getOpposite(), context, plain.provide(context, entity, direction), things.apply(Keys.in(level.registryAccess())));
        }
        @Override public int getPriority() { return PRIORITY; }
    }

    /**
     * What an External Storage finds at a plate. With an Access card that is our network. Otherwise it is what the handlers of
     * the loader show there, such as the intake of a machine card.
     */
    static final class PlateStorage<T> implements IExternalStorage<T> {
        private final ServerLevel level;
        private final BlockPos pos;
        private final Direction face;
        private final IExternalStorageContext context;
        private final IExternalStorage<T> plain;
        private final Things<T> things;
        /** What Refined Storage was last told of our network, and the state of the card that was read in. */
        private Map<ResKey, Long> shown = Map.of();
        private @Nullable Object read;
        private boolean access;

        PlateStorage(ServerLevel level, BlockPos pos, Direction face, IExternalStorageContext context, IExternalStorage<T> plain, Things<T> things) {
            this.level = level;
            this.pos = pos;
            this.face = face;
            this.context = context;
            this.plain = plain;
            this.things = things;
            access = access() != null;
        }

        private Faces.@Nullable Access access() {
            // With a machine card on the plate it takes results.
            CableEntity cable = level.isLoaded(pos) && level.getBlockEntity(pos) instanceof CableEntity c ? c : null;
            Faces.Access found = cable == null || cable.intakeAt(face) != null ? null : cable.accessAt(face, things.kind() == ResKey.Kind.FLUID);
            return found == null ? null : found.own();
        }

        /** What is in the list of Refined Storage because of this plate. */
        Map<ResKey, Long> shown() { return getAccessType() == AccessType.INSERT ? Map.of() : shown; }

        private Map<ResKey, Long> list(Faces.Access from) {
            Map<ResKey, Long> out = new HashMap<>();
            // It counts in smaller numbers than we do.
            from.each((key, amount) -> { if (amount > 0) out.put(key, Math.min(Integer.MAX_VALUE, amount)); });
            return out;
        }

        @Override public void update(INetwork network) {
            Faces.Access now = access();
            if (access != (now != null)) {
                access = now != null;
                things.reread(network);
                return;
            }
            if (now == null) {
                plain.update(network);
                return;
            }
            if (getAccessType() == AccessType.INSERT || now.asking()) return;
            Object state = now.state();
            if (state != null && state.equals(read)) return;
            Map<ResKey, Long> before = shown, after = list(now);
            IStorageCache<T> cache = things.cache(network);
            after.forEach((key, amount) -> {
                long more = amount - before.getOrDefault(key, 0L);
                if (more != 0) tell(cache, key, more);
            });
            before.forEach((key, amount) -> { if (!after.containsKey(key)) tell(cache, key, -amount); });
            cache.flush();
            shown = after;
            read = state;
        }
        private void tell(IStorageCache<T> cache, ResKey key, long more) {
            T thing = things.make(key, 1);
            if (thing == null) return;
            if (more > 0) cache.add(thing, (int) more, false, true);
            else cache.remove(thing, (int) -more, true);
        }

        @Override public Collection<T> getStacks() {
            Faces.Access now = access();
            access = now != null;
            if (now == null) {
                shown = Map.of();
                read = null;
                return plain.getStacks();
            }
            if (!now.asking()) {
                shown = list(now);
                read = now.state();
            }
            List<T> out = new ArrayList<>();
            shown.forEach((key, amount) -> {
                T thing = things.make(key, (int) (long) amount);
                if (thing != null) out.add(thing);
            });
            return out;
        }

        @Override public T insert(T thing, int size, Action action) {
            Faces.Access to = access();
            if (to == null) return plain.insert(thing, size, action);
            ResKey key = ours || size <= 0 || to.asking() || !things.accepts(context, thing) ? null : things.name(thing);
            return things.sized(thing, size - (key == null ? 0 : move(to, key, size, action, true)));
        }

        @Override public T extract(T thing, int size, int flags, Action action) {
            Faces.Access from = access();
            if (from == null) return plain.extract(thing, size, flags, action);
            if (ours || size <= 0 || from.asking()) return things.none();
            if ((flags & IComparer.COMPARE_NBT) != 0) {
                ResKey key = things.name(thing);
                return key == null ? things.none() : things.sized(thing, move(from, key, size, action, false));
            }
            // Any data will do, so the first of the kind that has some.
            BiPredicate<T, T> same = (a, b) -> things.same(a, b, flags & ~IComparer.COMPARE_QUANTITY);
            for (ResKey key : List.copyOf(shown.keySet())) {
                T one = things.make(key, 1);
                int moved = one == null || !same.test(one, thing) ? 0 : move(from, key, size, action, false);
                if (moved > 0) return things.sized(one, moved);
            }
            return things.none();
        }

        private static int move(Faces.Access access, ResKey key, int amount, Action action, boolean in) {
            int n = (int) Math.max(0, Math.min(amount, access.can(key, amount, in)));
            if (n > 0 && action == Action.PERFORM) {
                access.hold(key, n, in);
                access.move(key, n, in);
            }
            return n;
        }

        @Override public int getStored() {
            if (!access) return plain.getStored();
            long all = 0;
            for (long n : shown().values()) all += n;
            return (int) Math.min(Integer.MAX_VALUE, all);
        }
        /** Our network does not say how much it could hold, and Refined Storage shows this as its size. */
        @Override public long getCapacity() { return access ? getStored() : plain.getCapacity(); }
        @Override public int getPriority() { return context.getPriority(); }
        @Override public AccessType getAccessType() { return context.getAccessType(); }
        @Override public int getCacheDelta(int before, int size, @Nullable T left) {
            return getAccessType() == AccessType.INSERT ? 0 : left == null ? size : size - things.amount(left);
        }
    }

    @SuppressWarnings("unchecked")
    static <T> List<PlateStorage<T>> plates(IStorageCache<T> cache) {
        List<PlateStorage<T>> out = new ArrayList<>();
        for (var storage : cache.getStorages()) if (storage instanceof PlateStorage<?> plate) out.add((PlateStorage<T>) plate);
        return out;
    }
}
