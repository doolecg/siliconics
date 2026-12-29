package dev.siliconics.tank;

import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.mc.BaseBlockItem;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;

/** A tank in the hand. It keeps what was in it and shows how much as a bar. */
final class TankItem extends BaseBlockItem {
    private static final int BAR = 13, COLOUR = 0x3F76E4;

    TankItem(Block block, ItemProperties properties) { super(block, properties); }

    @Override public boolean isBarVisible(ItemStack stack) { return Stacks.has(stack, Tanks.HELD.get()); }
    @Override public int getBarWidth(ItemStack stack) {
        Tanks.Held held = Stacks.get(stack, Tanks.HELD.get());
        return held == null ? 0 : (int) Math.clamp(Math.round((double) BAR * held.amount() / Tanks.CAPACITY.get()), 1, BAR);
    }
    @Override public int getBarColor(ItemStack stack) { return COLOUR; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        super.appendHoverText(stack, context, tooltip, flag);
        Tanks.Held held = Stacks.get(stack, Tanks.HELD.get());
        lines.accept((held == null ? Text.of("tank.holds", buckets(Tanks.CAPACITY.get()))
                : Text.of("tank.held", Keys.in(RegistryAccess.EMPTY).name(held.fluid()), buckets(held.amount()), buckets(Tanks.CAPACITY.get()))).copy().withStyle(TextFormatting.GRAY));
    }
    static String buckets(long millibuckets) { return Text.number(millibuckets / 1_000.0); }
}
