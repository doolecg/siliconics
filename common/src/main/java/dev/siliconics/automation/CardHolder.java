package dev.siliconics.automation;

import dev.siliconics.Text;
import dev.siliconics.mc.BaseItem;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.InteractionResultHolder;
import dev.siliconics.mc.ItemContainerContents;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Results;
import dev.siliconics.mc.SimpleMenuProvider;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import dev.siliconics.platform.Platform;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

/** A case for cards, modules and recipe sticks. While it is carried, its contents show beside the screen of every plate and card. */
public final class CardHolder extends BaseItem {
    public static final int SLOTS = 27;

    CardHolder(ItemProperties properties) { super(properties); }

    static boolean takes(ItemStack stack) {
        return stack.getItem() instanceof CardItem || Automation.isModule(stack) || Stacks.is(stack, Automation.BLANK_CARD.get()) || Stacks.is(stack, RecipeStick.ITEM.get());
    }
    static boolean is(ItemStack stack) { return stack.getItem() instanceof CardHolder; }

    /** The first holder a player carries or wears, or an empty stack. */
    static ItemStack find(EntityPlayer player) {
        InventoryPlayer has = player.inventory;
        for (int i = 0; i < has.getSizeInventory(); i++) if (is(has.getStackInSlot(i))) return has.getStackInSlot(i);
        for (ItemStack worn : Platform.GET.worn(player)) if (is(worn)) return worn;
        return ItemStack.EMPTY;
    }

    /** Whether a player still has this very holder. */
    static boolean carries(EntityPlayer player, ItemStack holder) {
        if (holder.isEmpty()) return false;
        InventoryPlayer has = player.inventory;
        for (int i = 0; i < has.getSizeInventory(); i++) if (has.getStackInSlot(i) == holder) return true;
        for (ItemStack worn : Platform.GET.worn(player)) if (worn == holder) return true;
        return false;
    }

    /** The slots of a holder. They are empty and take nothing once the player no longer has it. */
    static ItemBox box(EntityPlayer player, ItemStack holder) {
        return new ItemBox(() -> carries(player, holder) ? holder : ItemStack.EMPTY, Automation.HELD::get, SLOTS, () -> player.inventory.markDirty());
    }

    /** Takes one matching thing out of the holder of a player, or nothing. */
    static ItemStack draw(EntityPlayer player, Predicate<ItemStack> wanted) {
        ItemStack holder = find(player);
        if (holder.isEmpty()) return ItemStack.EMPTY;
        ItemBox box = box(player, holder);
        for (int i = 0; i < SLOTS; i++) if (!box.getStackInSlot(i).isEmpty() && wanted.test(box.getStackInSlot(i))) return box.decrStackSize(i, 1);
        return ItemStack.EMPTY;
    }

    @Override public InteractionResultHolder<ItemStack> use(World level, EntityPlayer player, EnumHand hand) { return Results.held(used(level, player, hand), player, hand); }
    private EnumActionResult used(World level, EntityPlayer player, EnumHand hand) {
        if (player instanceof EntityPlayerMP p) {
            ItemStack holder = p.getHeldItem(hand);
            Platform.GET.openMenu(p, new SimpleMenuProvider((id, inventory, who) -> new CardHolderMenu(id, inventory, holder), Stacks.getHoverName(holder)), buf -> {});
        }
        return EnumActionResult.SUCCESS;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        lines.accept(Component.translatable(getTranslationKey() + ".hint").withStyle(TextFormatting.GRAY));
        List<ItemStack> in = Stacks.getOrDefault(stack, Automation.HELD.get(), ItemContainerContents.EMPTY).nonEmptyStream().map(ItemStack::copy).toList();
        if (!in.isEmpty()) lines.accept(Text.of("card_holder.holds", in.stream().mapToInt(ItemStack::getCount).sum()).copy().withStyle(TextFormatting.AQUA));
    }
}
