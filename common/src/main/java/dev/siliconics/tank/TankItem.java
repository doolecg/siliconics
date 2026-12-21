package dev.siliconics.tank;

import dev.siliconics.Keys;
import dev.siliconics.Text;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

/** A tank in the hand. It keeps what was in it and shows how much as a bar. */
final class TankItem extends BlockItem {
    private static final int BAR = 13, COLOUR = 0x3F76E4;

    TankItem(Block block, Properties properties) { super(block, properties); }

    @Override public boolean isBarVisible(ItemStack stack) { return stack.has(Tanks.HELD.get()); }
    @Override public int getBarWidth(ItemStack stack) {
        Tanks.Held held = stack.get(Tanks.HELD.get());
        return held == null ? 0 : (int) Math.clamp(Math.round((double) BAR * held.amount() / Tanks.CAPACITY.get()), 1, BAR);
    }
    @Override public int getBarColor(ItemStack stack) { return COLOUR; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, lines, flag);
        Tanks.Held held = stack.get(Tanks.HELD.get());
        lines.accept((held == null ? Text.of("tank.holds", buckets(Tanks.CAPACITY.get()))
                : Text.of("tank.held", Keys.in(RegistryAccess.EMPTY).name(held.fluid()), buckets(held.amount()), buckets(Tanks.CAPACITY.get()))).copy().withStyle(ChatFormatting.GRAY));
    }
    static String buckets(long millibuckets) { return Text.number(millibuckets / 1_000.0); }
}
