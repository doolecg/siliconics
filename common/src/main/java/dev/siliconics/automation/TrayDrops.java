package dev.siliconics.automation;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;

/** Keeps fluids, and item keys that cannot be turned into stacks, on the part that held them. */
public final class TrayDrops {
    private TrayDrops() {}

    public static void add(Keys keys, Map<ResKey, Long> tray, ItemStack part, List<ItemStack> out) {
        Map<ResKey, Long> saved = new LinkedHashMap<>();
        tray.forEach((key, count) -> {
            ItemStack one = key.kind() == ResKey.Kind.ITEM ? keys.stack(key, 1) : ItemStack.EMPTY;
            if (one.isEmpty()) {
                saved.put(key, count);
                return;
            }
            int most = one.getMaxStackSize();
            for (long left = count; left > 0; left -= most) out.add(one.copyWithCount((int) Math.min(left, most)));
        });
        if (!saved.isEmpty()) {
            part.set(Automation.TRAY_CONTENTS.get(), Map.copyOf(saved));
            part.set(DataComponents.MAX_STACK_SIZE, 1);
        }
    }

    public static Map<ResKey, Long> saved(ItemStack part) {
        return part.getOrDefault(Automation.TRAY_CONTENTS.get(), Map.of());
    }

    /** Creative placement keeps the item in hand, so hand over its tray contents only once. */
    public static void clear(ItemStack part) {
        if (!part.has(Automation.TRAY_CONTENTS.get())) return;
        part.remove(Automation.TRAY_CONTENTS.get());
        part.set(DataComponents.MAX_STACK_SIZE, part.getItem().getDefaultInstance().getMaxStackSize());
    }
}
