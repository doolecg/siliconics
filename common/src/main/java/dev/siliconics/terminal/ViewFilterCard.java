package dev.siliconics.terminal;

import org.jspecify.annotations.Nullable;
import dev.siliconics.mc.Results;
import net.minecraft.world.InteractionResultHolder;
import dev.siliconics.Text;
import dev.siliconics.automation.Filter;
import dev.siliconics.automation.FilterItem;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Platform;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import dev.siliconics.mc.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import dev.siliconics.mc.ItemContainerContents;
import net.minecraft.world.level.Level;

/** Fitted in a terminal, it limits the list to the kinds of its sample items. */
public final class ViewFilterCard extends Item {
    public static final int SAMPLES = 18;

    public ViewFilterCard(Properties properties) { super(properties.stacksTo(1)); }

    /** Whether the filter slots of a terminal take this: a view filter card, or a filter that cards use. */
    static boolean fits(ItemStack stack) { return stack.is(Terminals.VIEW_CARD.get()) || FilterItem.is(stack); }

    /** What a terminal with these cards shows. Everything, if no card holds a sample. */
    public static Predicate<ResKey> filter(List<ItemStack> cards) {
        Set<String> items = new HashSet<>(), fluids = new HashSet<>();
        Set<ResKey> chemicals = new HashSet<>();
        List<Filter> filters = cards.stream().map(Filter::of).filter(f -> !f.isEmpty()).toList();
        for (ItemStack card : cards) {
            if (!card.is(Terminals.VIEW_CARD.get())) continue;
            card.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().map(ItemStack::copy).forEach(sample -> {
                items.add(BuiltInRegistries.ITEM.getKey(sample.getItem()).toString());
                // A filled bucket stands for its fluid as well.
                var held = Platform.GET.drain(sample);
                if (held != null) fluids.add(BuiltInRegistries.FLUID.getKey(held.fluid()).toString());
                var chemical = Platform.GET.chemicals().in(sample);
                if (chemical != null) chemicals.add(chemical.key());
            });
        }
        if (items.isEmpty() && filters.isEmpty()) return key -> true;
        return key -> (key.kind() == ResKey.Kind.GAS ? chemicals.contains(key) : (key.kind() == ResKey.Kind.ITEM ? items : fluids).contains(key.id())) || filters.stream().anyMatch(f -> f.passes(key));
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private InteractionResult used(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer p) {
            ItemStack card = p.getItemInHand(hand);
            Platform.GET.openMenu(p, new SimpleMenuProvider((id, inventory, who) -> new ViewCardMenu(id, inventory, hand), card.getHoverName()),
                    buf -> buf.writeEnum(hand));
        }
        return InteractionResult.SUCCESS;
    }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        var samples = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().map(ItemStack::copy).toList();
        if (samples.isEmpty()) lines.accept(Text.of("view_card.blank").copy().withStyle(ChatFormatting.GRAY));
        samples.forEach(s -> lines.accept(s.getHoverName().copy().withStyle(ChatFormatting.GRAY)));
    }
}
