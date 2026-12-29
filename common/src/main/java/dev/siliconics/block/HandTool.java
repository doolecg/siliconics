package dev.siliconics.block;

import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import dev.siliconics.mc.UseOnContext;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.text.TextFormatting;

/** An item that acts on a block before the block reacts, so that a chest does not open when a cable is plugged into it. */
public abstract class HandTool extends BaseItem {
    protected HandTool(ItemProperties properties) { super(properties); }

    /** Return PASS to let the block react. Runs on both sides. */
    protected abstract EnumActionResult apply(ItemStack stack, UseOnContext context);

    /** Forge calls this by its name before the block is used. */
    public final EnumActionResult onItemUseFirst(ItemStack stack, UseOnContext context) { return apply(stack, context); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        lines.accept(Component.translatable(getTranslationKey() + ".hint").withStyle(TextFormatting.GRAY));
    }
}
