package dev.siliconics.forge.compat;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.storage.IMEMonitor;
import appeng.api.storage.IMEMonitorHandlerReceiver;
import appeng.api.storage.IStorageChannel;
import appeng.api.storage.IStorageMonitorable;
import appeng.api.storage.data.IAEStack;
import appeng.api.storage.data.IItemList;
import appeng.me.storage.ITickingMonitor;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Faces;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.tileentity.TileEntity;
import org.jspecify.annotations.Nullable;

/** A plate with an Access card as AE2 sees it: one storage for items and one for fluids. */
final class Ae2Plate implements IStorageMonitorable {
    private final Function<Boolean, Faces.@Nullable Access> access;
    private final TileEntity block;
    private final Side<?> items, fluids;

    Ae2Plate(Function<Boolean, Faces.@Nullable Access> access, TileEntity block) {
        this.access = access;
        this.block = block;
        items = new Side<>(false, SiliconicsAe2.items());
        fluids = new Side<>(true, SiliconicsAe2.fluids());
    }

    @SuppressWarnings("unchecked")
    @Override public <T extends IAEStack<T>> @Nullable IMEMonitor<T> getInventory(IStorageChannel<T> channel) {
        Side<?> side = channel == SiliconicsAe2.items() ? items : channel == SiliconicsAe2.fluids() ? fluids : null;
        return side == null || access.apply(side.fluid) == null ? null : (IMEMonitor<T>) side;
    }

    /** AE2 keeps a list of its own, and learns of changes here only by being told. Its bus asks for them at its own pace. */
    private final class Side<T extends IAEStack<T>> implements IMEMonitor<T>, ITickingMonitor {
        private final boolean fluid;
        private final IStorageChannel<T> channel;
        private final Map<IMEMonitorHandlerReceiver<T>, Object> listeners = new HashMap<>();
        private IActionSource source = SiliconicsAe2.SOURCE;
        /** What the listeners know, and the state it was read in. */
        private Map<ResKey, Long> told = new HashMap<>();
        private @Nullable Object state;

        Side(boolean fluid, IStorageChannel<T> channel) {
            this.fluid = fluid;
            this.channel = channel;
        }

        private Faces.@Nullable Access open() {
            Faces.Access now = block.isInvalid() ? null : access.apply(fluid);
            return now == null || now.asking() ? null : now;
        }
        @SuppressWarnings("unchecked")
        private @Nullable T stack(ResKey key, long amount) { return (T) SiliconicsAe2.stack(key, amount); }

        private long move(T what, Actionable mode, boolean in) {
            Faces.Access to = open();
            ResKey key = to == null || what.getStackSize() <= 0 ? null : SiliconicsAe2.name(what);
            long n = key == null ? 0 : Math.min(what.getStackSize(), to.can(key, what.getStackSize(), in));
            if (n <= 0) return 0;
            if (mode == Actionable.MODULATE) {
                to.hold(key, n, in);
                to.move(key, n, in);
                // The grid counts what it moved itself, so it is not told of that again.
                told.merge(key, in ? n : -n, (a, b) -> a + b == 0 ? null : a + b);
            }
            return n;
        }
        @Override public @Nullable T injectItems(T what, Actionable mode, IActionSource by) {
            long left = what.getStackSize() - move(what, mode, true);
            return left <= 0 ? null : what.copy().setStackSize(left);
        }
        @Override public @Nullable T extractItems(T what, Actionable mode, IActionSource by) {
            long out = move(what, mode, false);
            return out <= 0 ? null : what.copy().setStackSize(out);
        }

        @Override public IItemList<T> getAvailableItems(IItemList<T> out) {
            Faces.Access from = open();
            if (from != null) from.each((key, n) -> {
                T one = n <= 0 ? null : stack(key, n);
                if (one != null) out.add(one);
            });
            return out;
        }
        @Override public IItemList<T> getStorageList() { return getAvailableItems(channel.createList()); }

        @Override public TickRateModulation onTick() {
            Faces.Access from = access.apply(fluid);
            // While its network is asking the grid, what is here cannot be told apart from what is there.
            if (from != null && from.asking()) return TickRateModulation.SAME;
            Object now = from == null ? List.of() : from.state();
            if (now != null && now.equals(state)) return TickRateModulation.SLOWER;
            Map<ResKey, Long> have = new HashMap<>();
            if (from != null) from.each((key, n) -> { if (n > 0) have.merge(key, n, Long::sum); });
            List<T> changes = new ArrayList<>();
            have.forEach((key, n) -> change(changes, key, n - told.getOrDefault(key, 0L)));
            told.forEach((key, n) -> { if (!have.containsKey(key)) change(changes, key, -n); });
            told = have;
            state = now;
            if (changes.isEmpty()) return TickRateModulation.SLOWER;
            for (var one : List.copyOf(listeners.entrySet())) {
                if (one.getKey().isValid(one.getValue())) one.getKey().postChange(this, changes, source);
                else listeners.remove(one.getKey());
            }
            return TickRateModulation.URGENT;
        }
        private void change(List<T> to, ResKey key, long by) {
            T one = by == 0 ? null : stack(key, by);
            if (one != null) to.add(one);
        }

        @Override public void addListener(IMEMonitorHandlerReceiver<T> listener, Object token) { listeners.put(listener, token); }
        @Override public void removeListener(IMEMonitorHandlerReceiver<T> listener) { listeners.remove(listener); }
        @Override public void setActionSource(IActionSource by) { source = by; }
        @Override public IStorageChannel<T> getChannel() { return channel; }
        @Override public AccessRestriction getAccess() { return AccessRestriction.READ_WRITE; }
        @Override public boolean isPrioritized(T what) { return false; }
        @Override public boolean canAccept(T what) { return true; }
        @Override public int getPriority() { return 0; }
        @Override public int getSlot() { return 0; }
        @Override public boolean validForPass(int pass) { return true; }
    }
}
