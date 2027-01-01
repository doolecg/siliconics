package dev.siliconics.energy;

import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import dev.siliconics.core.Maths;
import dev.siliconics.Config;
import dev.siliconics.Text;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

/** A store of energy in the hand. It keeps its charge and shows it as a bar. */
final class StoreItem extends BlockItem {
    private static final int BAR = 13, COLOUR = 0x5FC48A;
    private final Config.Option<Long> holds;

    StoreItem(Block block, Properties properties, Config.Option<Long> holds) { super(block, properties); this.holds = holds; }

    private static long charge(ItemStack stack) { return stack.getOrDefault(Energy.CHARGE.get(), 0L); }
    private long capacity() { return holds.get(); }

    @Override public boolean isBarVisible(ItemStack stack) { return charge(stack) > 0; }
    @Override public int getBarWidth(ItemStack stack) { return (int) Maths.clamp(Math.round((double) BAR * charge(stack) / capacity()), 1, BAR); }
    @Override public int getBarColor(ItemStack stack) { return COLOUR; }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        super.appendHoverText(stack, context, tooltip, flag);
        lines.accept(Text.of("machine.energy", Text.count(charge(stack)), Text.count(capacity())).copy().withStyle(ChatFormatting.GRAY));
    }
}
