package dev.siliconics.automation;

import dev.siliconics.mc.Lookups;
import org.jspecify.annotations.Nullable;
import dev.siliconics.Keys;
import dev.siliconics.Text;
import dev.siliconics.mc.Results;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** A filter for the module slots of a card and the filter slots of a terminal. What it lets through is a {@link Filter} on the stack. */
public final class FilterItem extends Item {
    private static final int LISTED = 6;
    /** Whether it has lines for tags and mods, or only samples. */
    public final boolean advanced;

    FilterItem(Properties properties, boolean advanced) {
        super(properties.stacksTo(16));
        this.advanced = advanced;
    }

    public static boolean is(ItemStack stack) { return stack.getItem() instanceof FilterItem; }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private InteractionResult used(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer p) FilterMenu.open(p, FilterMenu.Source.hand(p, hand));
        return InteractionResult.SUCCESS;
    }

    /** What players call the thing a line names. */
    public static Component name(Keys keys, Filter.Line line) { return line.keys().isEmpty() ? Component.literal(line.text()) : keys.name(line.keys().get(0)); }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        lines.accept(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.GRAY));
        Filter f = Filter.of(stack);
        if (f.isEmpty() || !((Object) Lookups.of(context) instanceof RegistryAccess registries)) return;
        lines.accept(Text.of(f.deny() ? "plate.deny" : "plate.allow").copy().withStyle(ChatFormatting.AQUA));
        List<Filter.Line> all = f.lines();
        for (Filter.Line line : all.subList(0, Math.min(LISTED, all.size()))) {
            Component name = name(Keys.in(registries), line);
            lines.accept((line.not() ? Text.of("filter.not_line", name) : name).copy().withStyle(ChatFormatting.DARK_GRAY));
        }
        if (all.size() > LISTED) lines.accept(Text.of("filter.more", all.size() - LISTED).copy().withStyle(ChatFormatting.DARK_GRAY));
    }
}
