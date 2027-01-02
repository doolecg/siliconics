package dev.siliconics.forge;

import dev.siliconics.core.Maths;
import dev.siliconics.Keys;
import dev.siliconics.Siliconics;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.RegistryAccess;
import dev.siliconics.mc.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import org.jspecify.annotations.Nullable;

/**
 * Another block's items or fluids, seen as a {@link ResourcePort}. 1.20.1 has no transactions: the other block is asked what it
 * would do, then told to do it, and may then do something else. So nothing is counted as moved until it has really arrived,
 * whatever comes out that cannot go on is put back, and what the block will not take back either is dropped beside it, so
 * that a block that does not keep its word cannot make things vanish.
 */
public abstract class HandlerPort implements ResourcePort {
    /** How often one slot is asked again while it keeps giving or taking. Ends the loop with a block that always says yes. */
    private static final int ROUNDS = 64;

    final Keys keys;

    private HandlerPort(RegistryAccess registries) { keys = Keys.in(registries); }

    public static HandlerPort items(IItemHandler handler, RegistryAccess registries, Consumer<ItemStack> spill) { return new Items(handler, registries, spill); }
    public static HandlerPort fluids(IFluidHandler handler, RegistryAccess registries) { return new Fluids(handler, registries); }

    public static HandlerPort chemicals(ChemicalStore store, RegistryAccess registries) { return new Gases(store, registries); }

    static int clamp(long n) { return (int) Math.max(0, Math.min(Integer.MAX_VALUE, n)); }

    /** Blocks of many parts, such as a vault, hand out one handler at each part. */
    private record Same(Object handler, boolean items) {
        @Override public boolean equals(Object o) { return o instanceof Same s && s.handler == handler && s.items == items; }
        @Override public int hashCode() { return System.identityHashCode(handler); }
    }

    abstract int slots();
    abstract @Nullable ResKey keyAt(int slot);
    abstract long amountAt(int slot);
    /** How much of this would go in now. Nothing changes. */
    abstract long tryInsert(ResKey key, long amount);
    /** Puts it in and returns how much went in, which is never more than {@code amount}. */
    abstract long doInsert(ResKey key, long amount);
    /** How much of this would come out of one slot, or of any with {@code slot} below zero. Nothing changes. */
    abstract long tryExtract(int slot, ResKey key, long amount);
    /** Takes it out. Returns what really came out, which a block that misbehaves may make more, less or something else. */
    abstract List<ResAmount> doExtract(int slot, ResKey key, long amount);
    /** Leaves in the world what neither side will take. */
    abstract void spill(ResAmount lost);

    /** Gives back to the block what came out of it and could not go on. */
    final void putBack(ResKey key, long amount) {
        if (amount <= 0) return;
        long left = amount - doInsert(key, amount);
        if (left > 0) spill(new ResAmount(key, left));
    }

    @Override public long insert(ResKey key, long amount, boolean commit) {
        if (amount <= 0) return 0;
        return commit ? doInsert(key, amount) : tryInsert(key, amount);
    }

    @Override public long extract(ResKey key, long amount, boolean commit) {
        if (amount <= 0) return 0;
        if (!commit) return Math.min(amount, tryExtract(-1, key, amount));
        long got = 0;
        for (ResAmount out : doExtract(-1, key, amount)) {
            if (!out.key().equals(key)) { putBack(out.key(), out.amount()); continue; }
            long kept = Math.min(out.amount(), amount - got);
            got += kept;
            putBack(key, out.amount() - kept);
        }
        return got;
    }

    @Override public void each(BiConsumer<ResKey, Long> seen) {
        for (int i = 0, n = slots(); i < n; i++) {
            long amount = amountAt(i);
            ResKey key = amount > 0 ? keyAt(i) : null;
            if (key != null) seen.accept(key, amount);
        }
    }

    @Override public long take(Predicate<ResKey> filter, long max, Sink to) {
        long moved = 0;
        for (int i = 0; i < slots() && moved < max; i++) {
            ResKey key = keyAt(i);
            if (key == null || !filter.test(key)) continue;
            long can = tryExtract(i, key, Math.min(max - moved, amountAt(i)));
            long want = can <= 0 ? 0 : Math.min(can, to.offer(key, can, false));
            if (want <= 0) continue;
            for (ResAmount out : doExtract(i, key, want)) {
                if (!out.key().equals(key)) { putBack(out.key(), out.amount()); continue; }
                // The sink keeps its word for what it offered. What it takes beyond that is a bonus, the rest goes back.
                long done = Math.min(out.amount(), Math.max(0, to.offer(key, out.amount(), true)));
                moved += done;
                putBack(key, out.amount() - done);
            }
        }
        return moved;
    }

    @Override public long fill(ResKey key, long max, Source from) {
        long have = from.draw(key, max, false);
        long can = have <= 0 ? 0 : Math.min(have, tryInsert(key, have));
        if (can <= 0) return 0;
        // Put in first and drawn after, for exactly what went in. The source keeps its word, this block need not.
        long in = doInsert(key, can);
        if (in <= 0) return 0;
        long got = Math.max(0, from.draw(key, in, true));
        if (got < in) {
            long back = extract(key, in - got, true);
            Siliconics.LOG.error("A store gave {} of {} that it had offered {}; {} could not be taken back out", got, key, in, in - got - back);
        }
        return got;
    }

    @Override public long move(ResourcePort to, Predicate<ResKey> filter, long max) {
        if (!(to instanceof HandlerPort other)) return take(filter, max, to::insert);
        long moved = 0;
        for (int i = 0; i < slots() && moved < max; i++) {
            ResKey key = keyAt(i);
            if (key == null || !filter.test(key)) continue;
            long can = tryExtract(i, key, Math.min(max - moved, amountAt(i)));
            long want = can <= 0 ? 0 : Math.min(can, other.tryInsert(key, can));
            if (want <= 0) continue;
            for (ResAmount out : doExtract(i, key, want)) {
                long in = out.key().equals(key) ? other.doInsert(key, out.amount()) : 0;
                moved += in;
                putBack(out.key(), out.amount() - in);
            }
        }
        return moved;
    }

    /**
     * Each thing is first asked of the ports, then put in for real. If one falls short after all, what went in is taken
     * out again so that the caller still holds everything.
     */
    @Override public boolean fillAll(List<ResourcePort> items, List<ResourcePort> fluids, List<ResAmount> all) { return putAll(items, fluids, all); }
    static boolean putAll(List<ResourcePort> items, List<ResourcePort> fluids, List<ResAmount> all) {
        for (ResAmount a : all) {
            long left = a.amount();
            for (ResourcePort port : a.key().kind() == ResKey.Kind.ITEM ? items : fluids) if (left > 0) left -= port.insert(a.key(), left, false);
            if (left > 0) return false;
        }
        record Put(ResourcePort port, ResKey key, long amount) {}
        List<Put> done = new ArrayList<>();
        for (ResAmount a : all) {
            long left = a.amount();
            for (ResourcePort port : a.key().kind() == ResKey.Kind.ITEM ? items : fluids) {
                if (left <= 0) break;
                long in = port.insert(a.key(), left, true);
                if (in > 0) done.add(new Put(port, a.key(), in));
                left -= in;
            }
            if (left > 0) {
                for (Put p : dev.siliconics.core.Seq.reversed(done)) {
                    long back = p.port().extract(p.key(), p.amount(), true);
                    if (back < p.amount()) Siliconics.LOG.error("A machine would not give back {} of {} that it had taken; it keeps them", p.amount() - back, p.key());
                }
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ items
    private static final class Items extends HandlerPort {
        private final IItemHandler handler;
        private final Same source;
        private final Consumer<ItemStack> spill;

        Items(IItemHandler handler, RegistryAccess registries, Consumer<ItemStack> spill) {
            super(registries);
            this.handler = handler;
            source = new Same(handler, true);
            this.spill = spill;
        }
        @Override public Object source() { return source; }

        @Override int slots() { return handler.getSlots(); }
        @Override @Nullable ResKey keyAt(int slot) { return keys.of(handler.getStackInSlot(slot)); }
        @Override long amountAt(int slot) { return handler.getStackInSlot(slot).getCount(); }

        /** How many to offer one slot at a time: no more than a stack, so that no block is handed a stack it cannot hold. */
        private int chunk(ItemStack like, int slot, long left) {
            return (int) Math.min(left, Math.max(1, Math.min(handler.getSlotLimit(slot), like.getMaxStackSize())));
        }

        private long put(ResKey key, long amount, boolean simulate) {
            ItemStack like = keys.stack(key, 1);
            if (like.isEmpty()) return 0;
            long left = amount;
            for (int slot = 0; slot < handler.getSlots() && left > 0; slot++) {
                for (int round = 0; round < (simulate ? 1 : ROUNDS) && left > 0; round++) {
                    int offered = chunk(like, slot, left);
                    // A slot for far more than a stack is only asked about all of it. What goes in is handed over a stack at a time.
                    if (simulate && handler.getSlotLimit(slot) > like.getMaxStackSize()) offered = clamp(Math.min(left, (long) ROUNDS * offered));
                    ItemStack rest = handler.insertItem(slot, like.copyWithCount(offered), simulate);
                    boolean same = ItemStack.isSameItemSameTags(rest, like);
                    // A block that hands back something other than it was given is not trusted with it.
                    if (!simulate && !rest.isEmpty() && !same) spill.accept(rest);
                    int taken = Maths.clamp(offered - (same ? rest.getCount() : 0), 0, offered);
                    left -= taken;
                    if (taken < offered) break;
                }
            }
            return amount - left;
        }

        @Override long tryInsert(ResKey key, long amount) { return put(key, amount, true); }
        @Override long doInsert(ResKey key, long amount) { return put(key, amount, false); }

        @Override long tryExtract(int slot, ResKey key, long amount) {
            long got = 0;
            for (int s = Math.max(0, slot); s < (slot < 0 ? handler.getSlots() : slot + 1) && got < amount; s++) {
                ItemStack in = handler.getStackInSlot(s);
                if (!key.equals(keys.of(in))) continue;
                ItemStack out = handler.extractItem(s, clamp(Math.min(amount - got, in.getCount())), true);
                if (!key.equals(keys.of(out))) continue;
                // A slot that holds far more than a stack may still give only one at a time. It is emptied in rounds.
                boolean more = in.getCount() > out.getCount() && out.getCount() == out.getMaxStackSize();
                got += more ? Math.min(in.getCount(), (long) ROUNDS * out.getCount()) : out.getCount();
            }
            return Math.min(got, amount);
        }

        @Override List<ResAmount> doExtract(int slot, ResKey key, long amount) {
            List<ResAmount> out = new ArrayList<>();
            long got = 0;
            for (int s = Math.max(0, slot); s < (slot < 0 ? handler.getSlots() : slot + 1) && got < amount; s++) {
                if (!key.equals(keys.of(handler.getStackInSlot(s)))) continue;
                for (int round = 0; round < ROUNDS && got < amount; round++) {
                    ItemStack came = handler.extractItem(s, clamp(amount - got), false);
                    if (came.isEmpty()) break;
                    ResKey is = keys.of(came);
                    if (is == null) {
                        spill.accept(came);
                        break;
                    }
                    add(out, is, came.getCount());
                    if (!is.equals(key)) break;
                    got += came.getCount();
                }
            }
            return out;
        }

        @Override void spill(ResAmount lost) {
            ItemStack stack = keys.stack(lost.key(), 1);
            if (stack.isEmpty()) {
                Siliconics.LOG.error("Lost {} of {}, which this game no longer has", lost.amount(), lost.key());
                return;
            }
            for (long left = lost.amount(); left > 0; ) {
                int n = (int) Math.min(left, stack.getMaxStackSize());
                spill.accept(stack.copyWithCount(n));
                left -= n;
            }
        }
    }

    private static void add(List<ResAmount> out, ResKey key, long amount) {
        for (int i = 0; i < out.size(); i++) {
            if (out.get(i).key().equals(key)) {
                out.set(i, new ResAmount(key, out.get(i).amount() + amount));
                return;
            }
        }
        out.add(new ResAmount(key, amount));
    }

    // ------------------------------------------------------------------ fluids
    private static final class Fluids extends HandlerPort {
        private final IFluidHandler handler;
        private final Same source;

        Fluids(IFluidHandler handler, RegistryAccess registries) {
            super(registries);
            this.handler = handler;
            source = new Same(handler, false);
        }
        @Override public Object source() { return source; }

        private @Nullable ResKey key(FluidStack stack) { return stack.isEmpty() ? null : keys.of(stack.getFluid(), DataComponentPatch.ofTag(stack.getTag())); }

        private FluidStack stack(ResKey key, long amount) {
            Fluid fluid = Keys.fluid(key);
            DataComponentPatch patch = fluid == null ? null : keys.patch(key);
            return patch == null ? FluidStack.EMPTY : new FluidStack(fluid, clamp(amount), patch.tag());
        }

        @Override int slots() { return handler.getTanks(); }
        @Override @Nullable ResKey keyAt(int slot) { return key(handler.getFluidInTank(slot)); }
        @Override long amountAt(int slot) { return handler.getFluidInTank(slot).getAmount(); }

        private long put(ResKey key, long amount, IFluidHandler.FluidAction action) {
            FluidStack offered = stack(key, amount);
            return offered.isEmpty() ? 0 : Maths.clamp(handler.fill(offered, action), 0, offered.getAmount());
        }

        @Override long tryInsert(ResKey key, long amount) { return put(key, amount, IFluidHandler.FluidAction.SIMULATE); }
        @Override long doInsert(ResKey key, long amount) { return put(key, amount, IFluidHandler.FluidAction.EXECUTE); }

        /** A fluid handler is drained by what it holds rather than by tank, so {@code slot} only says what to drain. */
        @Override long tryExtract(int slot, ResKey key, long amount) {
            FluidStack asked = stack(key, amount);
            if (asked.isEmpty()) return 0;
            FluidStack out = handler.drain(asked, IFluidHandler.FluidAction.SIMULATE);
            return key.equals(key(out)) ? Math.min(out.getAmount(), amount) : 0;
        }

        @Override List<ResAmount> doExtract(int slot, ResKey key, long amount) {
            FluidStack asked = stack(key, amount);
            if (asked.isEmpty()) return List.of();
            FluidStack out = handler.drain(asked, IFluidHandler.FluidAction.EXECUTE);
            ResKey is = key(out);
            return is == null ? List.of() : List.of(new ResAmount(is, out.getAmount()));
        }

        /** A fluid cannot be left lying about, so this is the one place where a block that breaks its word costs something. */
        @Override void spill(ResAmount lost) { Siliconics.LOG.error("Lost {} mB of {}: a tank gave it out and would not take it back", lost.amount(), lost.key()); }
    }

    // ------------------------------------------------------------------ chemicals
    private static final class Gases extends HandlerPort {
        private final ChemicalStore store;

        Gases(ChemicalStore store, RegistryAccess registries) {
            super(registries);
            this.store = store;
        }

        @Override int slots() { return store.tanks(); }
        @Override @Nullable ResKey keyAt(int slot) { return store.at(slot); }
        @Override long amountAt(int slot) { return store.amount(slot); }
        @Override long tryInsert(ResKey key, long amount) { return Maths.clamp(store.insert(key, amount, false), 0, amount); }
        @Override long doInsert(ResKey key, long amount) { return Maths.clamp(store.insert(key, amount, true), 0, amount); }

        @Override long tryExtract(int slot, ResKey key, long amount) {
            long got = 0;
            for (int s = Math.max(0, slot); s < (slot < 0 ? slots() : slot + 1) && got < amount; s++) {
                ResAmount out = key.equals(store.at(s)) ? store.extract(s, amount - got, false) : null;
                if (out != null && out.key().equals(key)) got += out.amount();
            }
            return Math.min(got, amount);
        }

        @Override List<ResAmount> doExtract(int slot, ResKey key, long amount) {
            List<ResAmount> all = new ArrayList<>();
            long got = 0;
            for (int s = Math.max(0, slot); s < (slot < 0 ? slots() : slot + 1) && got < amount; s++) {
                ResAmount out = key.equals(store.at(s)) ? store.extract(s, amount - got, true) : null;
                if (out == null) continue;
                add(all, out.key(), out.amount());
                got += out.amount();
            }
            return all;
        }

        @Override void spill(ResAmount lost) { Siliconics.LOG.error("Lost {} mB of {}: a block gave it out and would not take it back", lost.amount(), lost.key()); }
    }

    /** The fluids and the chemicals of one block, as one. */
    record Both(ResourcePort fluids, ResourcePort chemicals) implements ResourcePort {
        private ResourcePort of(ResKey key) { return key.kind() == ResKey.Kind.GAS ? chemicals : fluids; }
        @Override public long insert(ResKey key, long amount, boolean commit) { return of(key).insert(key, amount, commit); }
        @Override public long extract(ResKey key, long amount, boolean commit) { return of(key).extract(key, amount, commit); }
        @Override public long fill(ResKey key, long max, Source from) { return of(key).fill(key, max, from); }
        @Override public long count(ResKey key) { return of(key).count(key); }
        @Override public void each(BiConsumer<ResKey, Long> seen) { fluids.each(seen); chemicals.each(seen); }
        @Override public @Nullable Object source() { return fluids.source(); }
        @Override public long move(ResourcePort to, Predicate<ResKey> filter, long max) {
            long moved = fluids.move(to, filter, max);
            return moved < max ? moved + chemicals.move(to, filter, max - moved) : moved;
        }
        @Override public long take(Predicate<ResKey> filter, long max, Sink to) {
            long moved = fluids.take(filter, max, to);
            return moved < max ? moved + chemicals.take(filter, max - moved, to) : moved;
        }
        @Override public boolean fillAll(List<ResourcePort> items, List<ResourcePort> fluids, List<ResAmount> all) { return putAll(items, fluids, all); }
    }
}
