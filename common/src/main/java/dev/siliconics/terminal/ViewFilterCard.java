package dev.siliconics.terminal;

import dev.siliconics.Text;
import dev.siliconics.automation.Filter;
import dev.siliconics.automation.FilterItem;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.BuiltInRegistries;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.DataComponents;
import dev.siliconics.mc.InteractionResultHolder;
import dev.siliconics.mc.ItemContainerContents;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Kind;
import dev.siliconics.mc.Results;
import dev.siliconics.mc.SimpleMenuProvider;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import dev.siliconics.platform.Platform;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

/** Fitted in a terminal, it limits the list to the kinds of its sample items. */
public final class ViewFilterCard extends BaseItem {
    public static final int SAMPLES = 18;

    public ViewFilterCard(ItemProperties properties) { super(properties.stacksTo(1)); }

    /** Whether the filter slots of a terminal take this: a view filter card, or a filter that cards use. */
    static boolean fits(ItemStack stack) { return Stacks.is(stack, Terminals.VIEW_CARD.get()) || FilterItem.is(stack); }

    /** What a terminal with these cards shows. Everything, if no card holds a sample. */
    public static Predicate<ResKey> filter(List<ItemStack> cards) {
        Set<String> items = new HashSet<>(), fluids = new HashSet<>();
        Set<ResKey> chemicals = new HashSet<>();
        List<Filter> filters = cards.stream().map(Filter::of).filter(f -> !f.isEmpty()).toList();
        for (ItemStack card : cards) {
            if (!Stacks.is(card, Terminals.VIEW_CARD.get())) continue;
            Stacks.getOrDefault(card, DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().map(ItemStack::copy).forEach(sample -> {
                items.add(Kind.of(sample).id().toString());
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

    @Override public InteractionResultHolder<ItemStack> use(World level, EntityPlayer player, EnumHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private EnumActionResult used(World level, EntityPlayer player, EnumHand hand) {
        if (player instanceof EntityPlayerMP p) {
            ItemStack card = p.getHeldItem(hand);
            Platform.GET.openMenu(p, new SimpleMenuProvider((id, inventory, who) -> new ViewCardMenu(id, inventory, hand), Stacks.getHoverName(card)),
                    buf -> buf.writeEnum(hand));
        }
        return EnumActionResult.SUCCESS;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        var samples = Stacks.getOrDefault(stack, DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().map(ItemStack::copy).toList();
        if (samples.isEmpty()) lines.accept(Text.of("view_card.blank").copy().withStyle(TextFormatting.GRAY));
        samples.forEach(s -> lines.accept(Stacks.getHoverName(s).copy().withStyle(TextFormatting.GRAY)));
    }
}
