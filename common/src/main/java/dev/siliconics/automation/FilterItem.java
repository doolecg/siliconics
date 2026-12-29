package dev.siliconics.automation;

import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.InteractionResultHolder;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.RegistryAccess;
import dev.siliconics.mc.Results;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

/** A filter for the module slots of a card and the filter slots of a terminal. What it lets through is a {@link Filter} on the stack. */
public final class FilterItem extends BaseItem {
    private static final int LISTED = 6;
    /** Whether it has lines for tags and mods, or only samples. */
    public final boolean advanced;

    FilterItem(ItemProperties properties, boolean advanced) {
        super(properties.stacksTo(16));
        this.advanced = advanced;
    }

    public static boolean is(ItemStack stack) { return stack.getItem() instanceof FilterItem; }

    @Override public InteractionResultHolder<ItemStack> use(World level, EntityPlayer player, EnumHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private EnumActionResult used(World level, EntityPlayer player, EnumHand hand) {
        if (player instanceof EntityPlayerMP p) FilterMenu.open(p, FilterMenu.Source.hand(p, hand));
        return EnumActionResult.SUCCESS;
    }

    /** What players call the thing a line names. */
    public static Component name(Keys keys, Filter.Line line) { return line.keys().isEmpty() ? Component.literal(line.text()) : keys.name(line.keys().getFirst()); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        lines.accept(Component.translatable(getTranslationKey() + ".hint").withStyle(TextFormatting.GRAY));
        Filter f = Filter.of(stack);
        if (f.isEmpty() || !(context.registries() instanceof RegistryAccess registries)) return;
        lines.accept(Text.of(f.deny() ? "plate.deny" : "plate.allow").copy().withStyle(TextFormatting.AQUA));
        List<Filter.Line> all = f.lines();
        for (Filter.Line line : all.subList(0, Math.min(LISTED, all.size()))) {
            Component name = name(Keys.in(registries), line);
            lines.accept((line.not() ? Text.of("filter.not_line", name) : name).copy().withStyle(TextFormatting.DARK_GRAY));
        }
        if (all.size() > LISTED) lines.accept(Text.of("filter.more", all.size() - LISTED).copy().withStyle(TextFormatting.DARK_GRAY));
    }
}
