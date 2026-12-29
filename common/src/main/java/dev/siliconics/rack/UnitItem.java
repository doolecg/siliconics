package dev.siliconics.rack;

import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;

/** A unit that only goes in a rack. Its tooltip says how much of a rack it takes. */
public final class UnitItem extends BaseItem {
    public UnitItem(ItemProperties properties) { super(properties); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        UnitType type = UnitType.of(stack);
        if (type != null) lines.accept(Component.translatable(type.height == 1 ? "siliconics.rack.one_unit" : "siliconics.rack.units", type.height).withStyle(TextFormatting.GRAY));
    }
}
