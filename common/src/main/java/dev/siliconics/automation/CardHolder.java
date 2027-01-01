package dev.siliconics.automation;

import org.jspecify.annotations.Nullable;
import dev.siliconics.mc.Results;
import net.minecraft.world.InteractionResultHolder;
import dev.siliconics.Text;
import dev.siliconics.platform.Platform;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import dev.siliconics.mc.ItemContainerContents;
import net.minecraft.world.level.Level;

/** A case for cards, modules and recipe sticks. While it is carried, its contents show beside the screen of every plate and card. */
public final class CardHolder extends Item {
    public static final int SLOTS = 27;

    CardHolder(Properties properties) { super(properties); }

    static boolean takes(ItemStack stack) {
        return stack.getItem() instanceof CardItem || Automation.isModule(stack) || stack.is(Automation.BLANK_CARD.get()) || stack.is(RecipeStick.ITEM.get());
    }
    static boolean is(ItemStack stack) { return stack.getItem() instanceof CardHolder; }

    /** The first holder a player carries or wears, or an empty stack. */
    static ItemStack find(Player player) {
        Inventory has = player.getInventory();
        for (int i = 0; i < has.getContainerSize(); i++) if (is(has.getItem(i))) return has.getItem(i);
        for (ItemStack worn : Platform.GET.worn(player)) if (is(worn)) return worn;
        return ItemStack.EMPTY;
    }

    /** Whether a player still has this very holder. */
    static boolean carries(Player player, ItemStack holder) {
        if (holder.isEmpty()) return false;
        Inventory has = player.getInventory();
        for (int i = 0; i < has.getContainerSize(); i++) if (has.getItem(i) == holder) return true;
        for (ItemStack worn : Platform.GET.worn(player)) if (worn == holder) return true;
        return false;
    }

    /** The slots of a holder. They are empty and take nothing once the player no longer has it. */
    static ItemBox box(Player player, ItemStack holder) {
        return new ItemBox(() -> carries(player, holder) ? holder : ItemStack.EMPTY, Automation.HELD::get, SLOTS, () -> player.getInventory().setChanged());
    }

    /** Takes one matching thing out of the holder of a player, or nothing. */
    static ItemStack draw(Player player, Predicate<ItemStack> wanted) {
        ItemStack holder = find(player);
        if (holder.isEmpty()) return ItemStack.EMPTY;
        ItemBox box = box(player, holder);
        for (int i = 0; i < SLOTS; i++) if (!box.getItem(i).isEmpty() && wanted.test(box.getItem(i))) return box.removeItem(i, 1);
        return ItemStack.EMPTY;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private InteractionResult used(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer p) {
            ItemStack holder = p.getItemInHand(hand);
            Platform.GET.openMenu(p, new SimpleMenuProvider((id, inventory, who) -> new CardHolderMenu(id, inventory, holder), holder.getHoverName()), buf -> {});
        }
        return InteractionResult.SUCCESS;
    }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        lines.accept(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.GRAY));
        List<ItemStack> in = stack.getOrDefault(Automation.HELD.get(), ItemContainerContents.EMPTY).nonEmptyStream().map(ItemStack::copy).toList();
        if (!in.isEmpty()) lines.accept(Text.of("card_holder.holds", in.stream().mapToInt(ItemStack::getCount).sum()).copy().withStyle(ChatFormatting.AQUA));
    }
}
