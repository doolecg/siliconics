package dev.siliconics.whole;

import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;
import dev.siliconics.core.Maths;
import dev.siliconics.Text;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** What a reactor runs on. It wears out with the energy it gives, and shows what is left of it as a bar. */
public final class CellItem extends Item {
    private static final int BAR = 13, BLUE = 0x6EC2F5, AMBER = 0xF29E38;
    /** The share of its energy at which a player is warned. */
    static final double LOW = 0.1;

    CellItem(Properties properties) { super(properties.stacksTo(1)); }

    /** FE still in it. */
    public static long left(ItemStack cell) { return cell.getItem() instanceof CellItem ? Math.max(0, Wholes.CELL_FE.get() - cell.getOrDefault(Wholes.CELL_USED.get(), 0L)) : 0; }
    static void use(ItemStack cell, long fe) { cell.set(Wholes.CELL_USED.get(), cell.getOrDefault(Wholes.CELL_USED.get(), 0L) + fe); }
    static double share(ItemStack cell) { return (double) left(cell) / Wholes.CELL_FE.get(); }

    @Override public boolean isBarVisible(ItemStack stack) { return stack.has(Wholes.CELL_USED.get()); }
    @Override public int getBarWidth(ItemStack stack) { return (int) Maths.clamp(Math.round(BAR * share(stack)), 1, BAR); }
    @Override public int getBarColor(ItemStack stack) { return share(stack) <= LOW ? AMBER : BLUE; }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Text.of("reactor.cell_left", Text.percent(share(stack)), Text.brief(left(stack))).copy().withStyle(ChatFormatting.GRAY));
    }
}
