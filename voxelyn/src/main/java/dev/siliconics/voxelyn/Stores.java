package dev.siliconics.voxelyn;

import dev.siliconics.Keys;
import dev.siliconics.Reg;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.ResourcePort;
import dev.siliconics.wifi.Wifi;
import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Fluid;
import net.voxelyn.api.transfer.BlockLookup;
import net.voxelyn.api.transfer.BlockLookupCache;
import net.voxelyn.api.transfer.EnergyStorage;
import net.voxelyn.api.transfer.FluidStack;
import net.voxelyn.api.transfer.FluidStorage;
import net.voxelyn.api.transfer.ItemKey;
import net.voxelyn.api.transfer.ItemStorage;
import net.voxelyn.api.transfer.Transfer;
import net.voxelyn.api.transfer.TransferLookups;
import org.jspecify.annotations.Nullable;

/** Offers what this mod's blocks hold to every other mod. */
final class Stores {
    private Stores() {}

    static FluidStack fluid(Keys keys, ResKey key, long amount) {
        Fluid fluid = amount <= 0 ? null : Keys.fluid(key);
        DataComponentPatch patch = fluid == null ? null : keys.patch(key);
        return patch == null ? FluidStack.empty() : FluidStack.of(fluid, amount, patch);
    }
    static @Nullable ResKey key(Keys keys, ItemKey item) { return keys.of(item.item(), item.components()); }
    static @Nullable ResKey key(Keys keys, FluidStack fluid) { return fluid.isEmpty() ? null : keys.of(fluid.fluid(), fluid.components()); }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void register() {
        // Chargers of other mods fill the portable terminal. Nothing draws from it.
        TransferLookups.ITEM_ENERGY_STORAGE.registerForItem(Wifi.PORTABLE, (stack, lookup) -> new Portable(stack));
        for (var type : Reg.entities()) register((Supplier) type);
    }
    private static void register(Supplier<BlockEntityType<BlockEntity>> type) {
        TransferLookups.ITEM_STORAGE.registerForBlockEntity(type, Stores::items);
        TransferLookups.FLUID_STORAGE.registerForBlockEntity(type, Stores::fluids);
        TransferLookups.ENERGY_STORAGE.registerForBlockEntity(type, Stores::energy);
    }

    private static @Nullable ItemStorage items(BlockEntity be, @Nullable Direction side) {
        if (be instanceof Faces.Proxy p) return FarItems.of(p, side);
        Faces.Intake in = intake(be, side);
        if (in != null) return new IntakeItems(in, keys(be));
        Faces.Access access = access(be, side, false);
        if (access != null) return new AccessItems(fed(be, side) ? access.whole() : access, keys(be));
        Container c = be instanceof Faces.Items f ? f.itemsAt(side) : null;
        return c == null ? null : c instanceof WorldlyContainer w ? Transfer.wrap(w, side) : Transfer.wrap(c);
    }

    private static @Nullable FluidStorage fluids(BlockEntity be, @Nullable Direction side) {
        if (be instanceof Faces.Proxy p) return FarFluids.of(p, side);
        if (be instanceof Faces.Tank tank && server(be)) return new TankFluids(tank, keys(be));
        Faces.Intake in = intake(be, side);
        if (in != null) return new IntakeFluids(in, keys(be));
        Faces.Access access = access(be, side, true);
        return access == null ? null : new AccessFluids(fed(be, side) ? access.whole() : access, keys(be));
    }

    private static @Nullable EnergyStorage energy(BlockEntity be, @Nullable Direction side) {
        if (be instanceof Faces.Proxy p) return FarEnergy.of(p, side);
        EnergyPort port = be instanceof Faces.Energy f ? f.energyAt(side) : null;
        return port == null ? null : new PortEnergy(port);
    }

    private static boolean server(BlockEntity be) { return be.getLevel() != null && !be.getLevel().isClientSide(); }
    private static Keys keys(BlockEntity be) { return Keys.in(be.getLevel().registryAccess()); }
    /** Whether a plate with a machine card looks at this side. It puts in all of a recipe at once or nothing, so a card with a speed would never let a large one through. */
    private static boolean fed(BlockEntity be, @Nullable Direction side) {
        if (side == null) return false;
        BlockPos at = be.getBlockPos().relative(side);
        return be.getLevel().isLoaded(at) && be.getLevel().getBlockEntity(at) instanceof CableEntity c && c.intakeAt(side.getOpposite()) != null;
    }
    private static Faces.@Nullable Intake intake(BlockEntity be, @Nullable Direction side) { return be instanceof Faces.Intakes i && server(be) ? i.intakeAt(side) : null; }
    private static Faces.@Nullable Access access(BlockEntity be, @Nullable Direction side, boolean fluid) { return be instanceof Faces.Accesses a && server(be) ? a.accessAt(side, fluid) : null; }

    private record PortEnergy(EnergyPort port) implements EnergyStorage {
        @Override public long insert(long amount, boolean simulate) { return port.insert(amount, !simulate); }
        @Override public long extract(long amount, boolean simulate) { return port.extract(amount, !simulate); }
        @Override public long stored() { return port.stored(); }
        @Override public long capacity() { return port.capacity(); }
        @Override public boolean canInsert() { return true; }
        @Override public boolean canExtract() { return true; }
        @Override public @Nullable Runnable rollbackPoint() { return port.undo(); }
    }

    private record Portable(ItemStack stack) implements EnergyStorage {
        @Override public long insert(long amount, boolean simulate) {
            if (stack.getCount() != 1) return 0;
            long n = Math.max(0, Math.min(amount, capacity() - stored()));
            if (!simulate && n > 0) stack.set(Wifi.ENERGY.get(), (int) (stored() + n));
            return n;
        }
        @Override public long extract(long amount, boolean simulate) { return 0; }
        @Override public long stored() { return stack.getOrDefault(Wifi.ENERGY.get(), 0); }
        @Override public long capacity() { return Wifi.capacity(); }
        @Override public boolean canInsert() { return true; }
        @Override public boolean canExtract() { return false; }
        @Override public Runnable rollbackPoint() {
            Integer before = stack.get(Wifi.ENERGY.get());
            return () -> stack.set(Wifi.ENERGY.get(), before);
        }
    }

    private record TankFluids(Faces.Tank tank, Keys keys) implements FluidStorage {
        @Override public int tanks() { return 1; }
        @Override public FluidStack get(int index) {
            ResKey key = tank.stored() <= 0 ? null : tank.fluid();
            return key == null ? FluidStack.empty() : fluid(keys, key, tank.stored());
        }
        @Override public long capacity(int index) { return tank.capacity(); }
        @Override public boolean isValid(int index, FluidStack fluid) { return !fluid.isEmpty(); }
        @Override public long fill(FluidStack fluid, boolean simulate) {
            ResKey key = key(keys, fluid);
            return key == null ? 0 : tank.insert(key, fluid.amount(), !simulate);
        }
        @Override public FluidStack drain(FluidStack fluid, boolean simulate) {
            ResKey key = key(keys, fluid);
            return key == null ? FluidStack.empty() : fluid(keys, key, tank.extract(key, fluid.amount(), !simulate));
        }
        @Override public FluidStack drain(long max, boolean simulate) {
            FluidStack held = get(0);
            return held.isEmpty() || max <= 0 ? FluidStack.empty() : drain(held.withAmount(Math.min(max, held.amount())), simulate);
        }
        @Override public Runnable rollbackPoint() {
            ResKey was = tank.fluid();
            long before = was == null ? 0 : tank.stored();
            return () -> {
                ResKey now = tank.fluid();
                long has = now == null ? 0 : tank.stored();
                if (now != null && !now.equals(was)) { tank.extract(now, has, true); has = 0; }
                if (has > before) tank.extract(now, has - before, true);
                else if (has < before) tank.insert(was, before - has, true);
            };
        }
    }

    /**
     * What goes into an intake or through an access has an effect at once: it starts a machine, or lands in a network that may
     * put it into the chest of another mod. That cannot be taken back, so what a transaction moves is held until it is final.
     * Above zero in {@code pending} is put in, below zero taken out; one kind goes only one way in one transaction.
     */
    private abstract static class Held {
        final Keys keys;
        private Map<ResKey, Long> pending = Map.of();
        private boolean joined;

        Held(Keys keys) { this.keys = keys; }

        abstract void hold(ResKey key, long amount, boolean in);
        abstract void move(ResKey key, long amount, boolean in);

        final long waiting(ResKey key) { return pending.getOrDefault(key, 0L); }
        final boolean idle() { return pending.isEmpty(); }
        final void change(ResKey key, long n, boolean in) {
            hold(key, n, in);
            if (!joined) {
                move(key, n, in);
                return;
            }
            pending = new LinkedHashMap<>(pending);
            pending.merge(key, in ? n : -n, Long::sum);
        }

        /**
         * Also called by {@link net.voxelyn.api.transfer.Transaction#canJoin}, after which no transaction may follow. What is put in
         * then waits for nobody, so {@link #settle} moves it at the end of the tick, by when every transaction is over.
         */
        public final Runnable rollbackPoint() {
            Map<ResKey, Long> then = pending;
            boolean before = joined;
            joined = true;
            OPEN.add(this);
            return () -> {
                pending.forEach((key, now) -> {
                    long was = then.getOrDefault(key, 0L);
                    if (now != was) hold(key, Math.abs(was) - Math.abs(now), now > 0);
                });
                pending = then;
                joined = before;
            };
        }
        public final void committed() {
            Map<ResKey, Long> done = pending;
            pending = Map.of();
            joined = false;
            done.forEach((key, n) -> { if (n != 0) move(key, Math.abs(n), n > 0); });
        }
    }
    private static final Set<Held> OPEN = new ReferenceLinkedOpenHashSet<>();
    static void settle() {
        if (OPEN.isEmpty()) return;
        List<Held> all = List.copyOf(OPEN);
        OPEN.clear();
        all.forEach(Held::committed);
    }

    /** One slot or tank that always looks empty. */
    private abstract static class Taken extends Held {
        private final Faces.Intake intake;

        Taken(Faces.Intake intake, Keys keys) { super(keys); this.intake = intake; }

        @Override final void hold(ResKey key, long amount, boolean in) {}
        @Override final void move(ResKey key, long amount, boolean in) { intake.insert(key, amount, true); }
        final long take(@Nullable ResKey key, long amount, boolean simulate) {
            if (key == null || amount <= 0) return 0;
            long n = Math.min(amount, intake.insert(key, waiting(key) + amount, false) - waiting(key));
            if (n <= 0) return 0;
            if (!simulate) change(key, n, true);
            return n;
        }
    }

    private static final class IntakeItems extends Taken implements ItemStorage {
        IntakeItems(Faces.Intake intake, Keys keys) { super(intake, keys); }

        @Override public int size() { return 1; }
        @Override public ItemStack get(int slot) { return ItemStack.EMPTY; }
        @Override public ItemStack insert(int slot, ItemStack stack, boolean simulate) {
            long n = take(keys.of(stack), stack.getCount(), simulate);
            return n <= 0 ? stack : stack.copyWithCount((int) (stack.getCount() - n));
        }
        @Override public long insert(ItemKey item, long amount, boolean simulate) { return take(key(keys, item), amount, simulate); }
        @Override public ItemStack extract(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int limit(int slot) { return Integer.MAX_VALUE; }
        @Override public boolean isValid(int slot, ItemStack stack) { return !stack.isEmpty(); }
    }

    private static final class IntakeFluids extends Taken implements FluidStorage {
        IntakeFluids(Faces.Intake intake, Keys keys) { super(intake, keys); }

        @Override public int tanks() { return 1; }
        @Override public FluidStack get(int tank) { return FluidStack.empty(); }
        @Override public long capacity(int tank) { return Integer.MAX_VALUE; }
        @Override public boolean isValid(int tank, FluidStack fluid) { return !fluid.isEmpty(); }
        @Override public long fill(FluidStack fluid, boolean simulate) { return take(key(keys, fluid), fluid.amount(), simulate); }
        @Override public FluidStack drain(FluidStack fluid, boolean simulate) { return FluidStack.empty(); }
        @Override public FluidStack drain(long max, boolean simulate) { return FluidStack.empty(); }
    }

    /** The way in for our own plates, if what this was made for has one. */
    static @Nullable ResourcePort port(Object storage) { return storage instanceof Offered o ? o.access.port() : null; }

    /** One slot for each thing on offer and an empty one at the end to put into. */
    private abstract static class Offered extends Held {
        private final Faces.Access access;
        private List<ResKey> slots = List.of();

        Offered(Faces.Access access, Keys keys) { super(keys); this.access = access; }

        @Override final void hold(ResKey key, long amount, boolean in) { access.hold(key, amount, in); }
        @Override final void move(ResKey key, long amount, boolean in) { access.move(key, amount, in); }

        /** The list only changes between transactions, so that a pipe finds each thing where it saw it. */
        final int count() {
            if (idle()) slots = access.offered();
            return slots.size() + 1;
        }
        final @Nullable ResKey at(int slot) {
            if (slots.isEmpty() && idle()) slots = access.offered();
            return slot >= 0 && slot < slots.size() ? slots.get(slot) : null;
        }
        /** Without what is held to be taken out. */
        final long stored(@Nullable ResKey key) { return key == null ? 0 : access.stored(key); }
        final long change(@Nullable ResKey key, long amount, boolean in, boolean simulate) {
            if (key == null || amount <= 0 || (in ? waiting(key) < 0 : waiting(key) > 0)) return 0;
            long n = Math.min(amount, access.can(key, amount, in));
            if (n <= 0) return 0;
            if (!simulate) change(key, n, in);
            return n;
        }
    }

    private static final class AccessItems extends Offered implements ItemStorage {
        AccessItems(Faces.Access access, Keys keys) { super(access, keys); }

        @Override public int size() { return count(); }
        @Override public ItemStack get(int slot) {
            ResKey key = at(slot);
            long n = stored(key);
            return n <= 0 ? ItemStack.EMPTY : keys.stack(key, Ports.clamp(n));
        }
        @Override public ItemStack insert(int slot, ItemStack stack, boolean simulate) {
            long n = change(keys.of(stack), stack.getCount(), true, simulate);
            return n <= 0 ? stack : stack.copyWithCount((int) (stack.getCount() - n));
        }
        @Override public ItemStack extract(int slot, int amount, boolean simulate) {
            ResKey key = at(slot);
            long n = change(key, amount, false, simulate);
            return n <= 0 ? ItemStack.EMPTY : keys.stack(key, (int) n);
        }
        // Without these every slot would be tried, and there is one for each kind of thing in the network.
        @Override public long insert(ItemKey item, long amount, boolean simulate) { return change(key(keys, item), amount, true, simulate); }
        @Override public long extract(ItemKey item, long amount, boolean simulate) { return change(key(keys, item), amount, false, simulate); }
        @Override public long amount(ItemKey item) { return stored(key(keys, item)); }
        @Override public int limit(int slot) { return Integer.MAX_VALUE; }
        @Override public boolean isValid(int slot, ItemStack stack) { return !stack.isEmpty(); }
    }

    private static final class AccessFluids extends Offered implements FluidStorage {
        AccessFluids(Faces.Access access, Keys keys) { super(access, keys); }

        @Override public int tanks() { return count(); }
        @Override public FluidStack get(int tank) {
            ResKey key = at(tank);
            long n = stored(key);
            return n <= 0 ? FluidStack.empty() : fluid(keys, key, n);
        }
        @Override public long capacity(int tank) { return Integer.MAX_VALUE; }
        @Override public boolean isValid(int tank, FluidStack fluid) { return !fluid.isEmpty(); }
        @Override public long fill(FluidStack fluid, boolean simulate) { return change(key(keys, fluid), fluid.amount(), true, simulate); }
        @Override public FluidStack drain(FluidStack fluid, boolean simulate) {
            ResKey key = key(keys, fluid);
            return key == null ? FluidStack.empty() : fluid(keys, key, change(key, fluid.amount(), false, simulate));
        }
        @Override public FluidStack drain(long max, boolean simulate) {
            for (int i = 0, n = tanks(); i < n; i++) {
                ResKey key = at(i);
                FluidStack out = key == null ? FluidStack.empty() : fluid(keys, key, change(key, max, false, simulate));
                if (!out.isEmpty()) return out;
            }
            return FluidStack.empty();
        }
    }

    /**
     * The far storage of a {@link Faces.Proxy}, looked up again only when the far block changes. A pipe may keep one for as long as
     * it likes, so each call asks again where the far block is. While that is not loaded or no longer there, it holds and takes nothing.
     */
    private static final class Far<S> {
        private final BlockLookup<S, Direction> what;
        private final Faces.Proxy proxy;
        private final @Nullable Direction side;
        private @Nullable BlockLookupCache<S, Direction> cache;
        private boolean busy;

        Far(BlockLookup<S, Direction> what, Faces.Proxy proxy, @Nullable Direction side) { this.what = what; this.proxy = proxy; this.side = side; }

        @Nullable S get() {
            Faces.Target t = proxy.proxyAt(side);
            if (t == null) return null;
            ServerLevel level = t.level();
            if (cache == null || cache.level() != level || !cache.pos().equals(t.pos())) cache = what.cache(level, t.pos());
            return cache.find(t.side());
        }
        <R> R ask(Function<S, R> question, Supplier<R> otherwise) {
            // The far block may itself read what stands next to it, which could be this link.
            if (busy) return otherwise.get();
            busy = true;
            try {
                S s = get();
                return s == null ? otherwise.get() : question.apply(s);
            } finally {
                busy = false;
            }
        }
        void tell(Consumer<S> what) {
            ask(s -> {
                what.accept(s);
                return true;
            }, () -> false);
        }
    }

    /** The far storage itself, or what was given if it is the block's own. Plates look through a link, as the block behind it may be one that they know. */
    static @Nullable ItemStorage through(@Nullable ItemStorage storage) { return storage instanceof FarItems f ? f.far.get() : storage; }
    static @Nullable FluidStorage through(@Nullable FluidStorage storage) { return storage instanceof FarFluids f ? f.far.get() : storage; }

    private record FarEnergy(Far<EnergyStorage> far) implements EnergyStorage {
        static @Nullable EnergyStorage of(Faces.Proxy proxy, @Nullable Direction side) {
            Far<EnergyStorage> far = new Far<>(TransferLookups.ENERGY_STORAGE, proxy, side);
            return far.get() == null ? null : new FarEnergy(far);
        }
        @Override public long insert(long amount, boolean simulate) { return far.ask(s -> s.insert(amount, simulate), () -> 0L); }
        @Override public long extract(long amount, boolean simulate) { return far.ask(s -> s.extract(amount, simulate), () -> 0L); }
        @Override public long stored() { return far.ask(EnergyStorage::stored, () -> 0L); }
        @Override public long capacity() { return far.ask(EnergyStorage::capacity, () -> 0L); }
        @Override public boolean canInsert() { return far.ask(EnergyStorage::canInsert, () -> false); }
        @Override public boolean canExtract() { return far.ask(EnergyStorage::canExtract, () -> false); }
        @Override public @Nullable Runnable rollbackPoint() { return far.ask(EnergyStorage::rollbackPoint, () -> null); }
        @Override public void committed() { far.tell(EnergyStorage::committed); }
    }

    private record FarItems(Far<ItemStorage> far) implements ItemStorage {
        static @Nullable ItemStorage of(Faces.Proxy proxy, @Nullable Direction side) {
            Far<ItemStorage> far = new Far<>(TransferLookups.ITEM_STORAGE, proxy, side);
            return far.get() == null ? null : new FarItems(far);
        }
        private <R> R slot(int slot, Function<ItemStorage, R> ask, R otherwise) { return far.ask(s -> slot < s.size() ? ask.apply(s) : otherwise, () -> otherwise); }
        @Override public int size() { return far.ask(ItemStorage::size, () -> 0); }
        @Override public ItemStack get(int slot) { return slot(slot, s -> s.get(slot), ItemStack.EMPTY); }
        @Override public ItemStack insert(int slot, ItemStack stack, boolean simulate) { return slot(slot, s -> s.insert(slot, stack, simulate), stack); }
        @Override public ItemStack extract(int slot, int amount, boolean simulate) { return slot(slot, s -> s.extract(slot, amount, simulate), ItemStack.EMPTY); }
        @Override public int limit(int slot) { return slot(slot, s -> s.limit(slot), 0); }
        @Override public boolean isValid(int slot, ItemStack stack) { return slot(slot, s -> s.isValid(slot, stack), false); }
        @Override public long insert(ItemKey item, long amount, boolean simulate) { return far.ask(s -> s.insert(item, amount, simulate), () -> 0L); }
        @Override public long extract(ItemKey item, long amount, boolean simulate) { return far.ask(s -> s.extract(item, amount, simulate), () -> 0L); }
        @Override public long amount(ItemKey item) { return far.ask(s -> s.amount(item), () -> 0L); }
        @Override public @Nullable Runnable rollbackPoint() { return far.ask(ItemStorage::rollbackPoint, () -> null); }
        @Override public void committed() { far.tell(ItemStorage::committed); }
    }

    private record FarFluids(Far<FluidStorage> far) implements FluidStorage {
        static @Nullable FluidStorage of(Faces.Proxy proxy, @Nullable Direction side) {
            Far<FluidStorage> far = new Far<>(TransferLookups.FLUID_STORAGE, proxy, side);
            return far.get() == null ? null : new FarFluids(far);
        }
        private <R> R tank(int tank, Function<FluidStorage, R> ask, R otherwise) { return far.ask(s -> tank < s.tanks() ? ask.apply(s) : otherwise, () -> otherwise); }
        @Override public int tanks() { return far.ask(FluidStorage::tanks, () -> 0); }
        @Override public FluidStack get(int tank) { return tank(tank, s -> s.get(tank), FluidStack.empty()); }
        @Override public long capacity(int tank) { return tank(tank, s -> s.capacity(tank), 0L); }
        @Override public boolean isValid(int tank, FluidStack fluid) { return tank(tank, s -> s.isValid(tank, fluid), false); }
        @Override public long fill(FluidStack fluid, boolean simulate) { return far.ask(s -> s.fill(fluid, simulate), () -> 0L); }
        @Override public FluidStack drain(FluidStack fluid, boolean simulate) { return far.ask(s -> s.drain(fluid, simulate), FluidStack::empty); }
        @Override public FluidStack drain(long max, boolean simulate) { return far.ask(s -> s.drain(max, simulate), FluidStack::empty); }
        @Override public @Nullable Runnable rollbackPoint() { return far.ask(FluidStorage::rollbackPoint, () -> null); }
        @Override public void committed() { far.tell(FluidStorage::committed); }
    }
}
