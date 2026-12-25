package dev.siliconics.neoforge.compat;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Faces;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** A plate with an Access card as AE2 sees it, items and fluids in one. */
final class Ae2Plate implements MEStorage {
    private final Faces.@Nullable Access items, fluids;
    private final Keys keys;
    /** The names of what was on offer. {@link Keys} forgets the oldest names, which would be all of them in a list longer than it keeps. */
    private final Map<ResKey, AEKey> known = new HashMap<>();
    /** The last list, and the state of both cards it was made in. AE2 asks for it each tick while one of its terminals is open. */
    private KeyCounter list = new KeyCounter();
    private @Nullable Object listed;

    Ae2Plate(Faces.@Nullable Access items, Faces.@Nullable Access fluids, Keys keys) {
        this.items = items;
        this.fluids = fluids;
        this.keys = keys;
    }

    @Override public long insert(AEKey what, long amount, Actionable mode, IActionSource source) { return move(what, amount, mode, true); }
    @Override public long extract(AEKey what, long amount, Actionable mode, IActionSource source) { return move(what, amount, mode, false); }

    private long move(AEKey what, long amount, Actionable mode, boolean in) {
        Faces.Access access = what instanceof AEItemKey ? items : what instanceof AEFluidKey ? fluids : null;
        ResKey key = access == null || amount <= 0 || access.asking() ? null : SiliconicsAe2.name(keys, what);
        long n = key == null ? 0 : Math.min(amount, access.can(key, amount, in));
        if (n <= 0) return 0;
        if (mode == Actionable.MODULATE) {
            access.hold(key, n, in);
            access.move(key, n, in);
        }
        return n;
    }

    @Override public void getAvailableStacks(KeyCounter out) {
        if (items != null && items.asking() || fluids != null && fluids.asking()) return;
        Object a = items == null ? List.of() : items.state(), b = fluids == null ? List.of() : fluids.state();
        Object now = a == null || b == null ? null : List.of(a, b);
        if (now == null || !now.equals(listed)) {
            list = new KeyCounter();
            list(list);
            listed = now;
        }
        out.addAll(list);
    }

    private void list(KeyCounter out) {
        int[] seen = {0};
        for (Faces.Access access : new Faces.Access[] {items, fluids}) {
            if (access == null) continue;
            access.each((name, n) -> {
                AEKey key = known.computeIfAbsent(name, k -> SiliconicsAe2.key(keys, k));
                if (key != null) out.add(key, n);
                seen[0]++;
            });
        }
        if (known.size() > 2 * seen[0] + 256) known.clear();
    }

    @Override public Component getDescription() { return Component.translatable("item.siliconics.port_plate"); }
}
