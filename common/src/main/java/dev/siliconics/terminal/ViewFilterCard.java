package dev.siliconics.terminal;

import dev.siliconics.mc.Results;
import net.minecraft.world.InteractionResultHolder;
import dev.siliconics.Text;
import dev.siliconics.core.ResKey;
import dev.siliconics.platform.Platform;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

/** Fitted in a terminal, it limits the list to the kinds of its sample items. */
public final class ViewFilterCard extends Item {
    public static final int SAMPLES = 18;

    public ViewFilterCard(Properties properties) { super(properties.stacksTo(1)); }

    /** What a terminal with these cards shows. Everything, if no card holds a sample. */
    public static Predicate<ResKey> filter(List<ItemStack> cards) {
        Set<String> items = new HashSet<>(), fluids = new HashSet<>();
        for (ItemStack card : cards) {
            if (!card.is(Terminals.VIEW_CARD.get())) continue;
            card.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().map(ItemStack::copy).forEach(sample -> {
                items.add(BuiltInRegistries.ITEM.getKey(sample.getItem()).toString());
                // A filled bucket stands for its fluid as well.
                var held = Platform.GET.drain(sample);
                if (held != null) fluids.add(BuiltInRegistries.FLUID.getKey(held.fluid()).toString());
            });
        }
        if (items.isEmpty()) return key -> true;
        return key -> (key.kind() == ResKey.Kind.ITEM ? items : fluids).contains(key.id());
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

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        var samples = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().map(ItemStack::copy).toList();
        if (samples.isEmpty()) lines.accept(Text.of("view_card.blank").copy().withStyle(ChatFormatting.GRAY));
        samples.forEach(s -> lines.accept(s.getHoverName().copy().withStyle(ChatFormatting.GRAY)));
    }
}
