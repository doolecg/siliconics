package dev.siliconics.block;

import dev.siliconics.platform.UsedFirst;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;

/** An item that acts on a block before the block reacts, so that a chest does not open when a cable is plugged into it. */
public abstract class HandTool extends Item implements UsedFirst {
    protected HandTool(Properties properties) { super(properties); }

    /** Return PASS to let the block react. Runs on both sides. */
    protected abstract InteractionResult apply(ItemStack stack, UseOnContext context);

    @Override public final InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) { return apply(stack, context); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.GRAY));
    }
}
