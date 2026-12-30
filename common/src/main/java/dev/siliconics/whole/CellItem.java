package dev.siliconics.whole;

import dev.siliconics.Text;
import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import java.util.List;
import net.minecraft.item.ItemStack;
import net.minecraft.util.text.TextFormatting;

/** What a reactor runs on. It wears out with the energy it gives, and shows what is left of it as a bar. */
public final class CellItem extends BaseItem {
    private static final int BAR = 13, BLUE = 0x6EC2F5, AMBER = 0xF29E38;
    /** The share of its energy at which a player is warned. */
    static final double LOW = 0.1;

    CellItem(ItemProperties properties) { super(properties.stacksTo(1)); }

    /** FE still in it. */
    public static long left(ItemStack cell) { return cell.getItem() instanceof CellItem ? Math.max(0, Wholes.CELL_FE.get() - Stacks.getOrDefault(cell, Wholes.CELL_USED.get(), 0L)) : 0; }
    static void use(ItemStack cell, long fe) { Stacks.set(cell, Wholes.CELL_USED.get(), Stacks.getOrDefault(cell, Wholes.CELL_USED.get(), 0L) + fe); }
    static double share(ItemStack cell) { return (double) left(cell) / Wholes.CELL_FE.get(); }

    @Override public boolean isBarVisible(ItemStack stack) { return Stacks.has(stack, Wholes.CELL_USED.get()); }
    @Override public int getBarWidth(ItemStack stack) { return (int) Math.clamp(Math.round(BAR * share(stack)), 1, BAR); }
    @Override public int getBarColor(ItemStack stack) { return share(stack) <= LOW ? AMBER : BLUE; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Text.of("reactor.cell_left", Text.percent(share(stack)), Text.brief(left(stack))).copy().withStyle(TextFormatting.GRAY));
    }
}
