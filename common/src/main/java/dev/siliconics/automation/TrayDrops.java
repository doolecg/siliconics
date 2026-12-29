package dev.siliconics.automation;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.DataComponents;
import dev.siliconics.mc.Stacks;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.item.ItemStack;

/** Keeps item keys that cannot be turned into stacks on the part that held them. */
public final class TrayDrops {
    private TrayDrops() {}

    public static void add(Keys keys, Map<ResKey, Long> tray, ItemStack part, List<ItemStack> out) {
        Map<ResKey, Long> saved = new LinkedHashMap<>();
        tray.forEach((key, count) -> {
            if (key.kind() != ResKey.Kind.ITEM) return;
            ItemStack one = keys.stack(key, 1);
            if (one.isEmpty()) {
                saved.put(key, count);
                return;
            }
            int most = one.getMaxStackSize();
            for (long left = count; left > 0; left -= most) out.add(Stacks.copyWithCount(one, (int) Math.min(left, most)));
        });
        if (!saved.isEmpty()) {
            Stacks.set(part, Automation.TRAY_CONTENTS.get(), Map.copyOf(saved));
            Stacks.set(part, DataComponents.MAX_STACK_SIZE, 1);
        }
    }

    public static Map<ResKey, Long> saved(ItemStack part) {
        return Stacks.getOrDefault(part, Automation.TRAY_CONTENTS.get(), Map.of());
    }

    /** Creative placement keeps the item in hand, so hand over its tray contents only once. */
    public static void clear(ItemStack part) {
        if (!Stacks.has(part, Automation.TRAY_CONTENTS.get())) return;
        Stacks.remove(part, Automation.TRAY_CONTENTS.get());
        Stacks.set(part, DataComponents.MAX_STACK_SIZE, Stacks.of(part.getItem()).getMaxStackSize());
    }
}
