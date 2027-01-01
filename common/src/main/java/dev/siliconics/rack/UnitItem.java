package dev.siliconics.rack;

import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A unit that only goes in a rack. Its tooltip says how much of a rack it takes. */
public final class UnitItem extends Item {
    public UnitItem(Properties properties) { super(properties); }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        UnitType type = UnitType.of(stack);
        if (type != null) lines.accept(Component.translatable(type.height == 1 ? "siliconics.rack.one_unit" : "siliconics.rack.units", type.height).withStyle(ChatFormatting.GRAY));
    }
}
