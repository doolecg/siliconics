package dev.siliconics.energy;

import dev.siliconics.Config;
import dev.siliconics.Text;
import dev.siliconics.mc.BaseBlockItem;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;

/** A store of energy in the hand. It keeps its charge and shows it as a bar. */
final class StoreItem extends BaseBlockItem {
    private static final int BAR = 13, COLOUR = 0x5FC48A;
    private final Config.Option<Long> holds;

    StoreItem(Block block, ItemProperties properties, Config.Option<Long> holds) { super(block, properties); this.holds = holds; }

    private static long charge(ItemStack stack) { return Stacks.getOrDefault(stack, Energy.CHARGE.get(), 0L); }
    private long capacity() { return holds.get(); }

    @Override public boolean isBarVisible(ItemStack stack) { return charge(stack) > 0; }
    @Override public int getBarWidth(ItemStack stack) { return (int) Math.clamp(Math.round((double) BAR * charge(stack) / capacity()), 1, BAR); }
    @Override public int getBarColor(ItemStack stack) { return COLOUR; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        super.appendHoverText(stack, context, tooltip, flag);
        lines.accept(Text.of("machine.energy", Text.count(charge(stack)), Text.count(capacity())).copy().withStyle(TextFormatting.GRAY));
    }
}
