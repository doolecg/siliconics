package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jspecify.annotations.Nullable;

/** Base of the mod's items. It turns the calls of 1.12.2 into those of newer versions, which the items override. */
public class BaseItem extends Item {
    public BaseItem(ItemProperties p) { setMaxStackSize(p.stack); if (p.durability > 0) setMaxDamage(p.durability); }

    @Override public String getTranslationKey() { ResourceLocation id = getRegistryName(); return id == null ? super.getTranslationKey() : "item." + id.getNamespace() + "." + id.getPath(); }
    @Override public String getTranslationKey(ItemStack stack) { return getTranslationKey(); }
    public Component getName(ItemStack stack) { return Component.translatable(getTranslationKey()); }
    @Override public final String getItemStackDisplayName(ItemStack stack) { return getName(stack).coded(); }
    @Override public int getItemStackLimit(ItemStack stack) { return Stacks.getOrDefault(stack, DataComponents.MAX_STACK_SIZE, maxStackSize); }

    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {}
    @SideOnly(Side.CLIENT) @Override public final void addInformation(ItemStack stack, @Nullable World level, List<String> out, ITooltipFlag flag) { hover(stack, level, out, flag, this::appendHoverText); }
    interface Hover { void add(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag); }
    static void hover(ItemStack stack, @Nullable World level, List<String> out, ITooltipFlag flag, Hover from) {
        List<Component> lines = new ArrayList<>();
        from.add(stack, new TooltipContext(level == null ? null : RegistryAccess.GAME, level), lines, new TooltipFlag(flag.isAdvanced()));
        for (Component line : lines) out.add(line.coded());
    }

    public InteractionResultHolder<ItemStack> use(World level, EntityPlayer player, EnumHand hand) { return InteractionResultHolder.pass(player.getHeldItem(hand)); }
    @Override public final ActionResult<ItemStack> onItemRightClick(World level, EntityPlayer player, EnumHand hand) {
        InteractionResultHolder<ItemStack> r = use(level, player, hand);
        return new ActionResult<>(r.result(), r.object());
    }
    public EnumActionResult useOn(UseOnContext context) { return EnumActionResult.PASS; }
    @Override public final EnumActionResult onItemUse(EntityPlayer player, World level, BlockPos pos, EnumHand hand, EnumFacing side, float x, float y, float z) { return useOn(context(player, level, pos, hand, side, x, y, z)); }
    /** Before the block itself is asked. */
    public EnumActionResult onItemUseFirst(ItemStack stack, UseOnContext context) { return EnumActionResult.PASS; }
    @Override public final EnumActionResult onItemUseFirst(EntityPlayer player, World level, BlockPos pos, EnumFacing side, float x, float y, float z, EnumHand hand) {
        return onItemUseFirst(player.getHeldItem(hand), context(player, level, pos, hand, side, x, y, z));
    }
    static UseOnContext context(EntityPlayer player, World level, BlockPos pos, EnumHand hand, EnumFacing side, float x, float y, float z) {
        return new UseOnContext(level, player, hand, player.getHeldItem(hand), new BlockHitResult(new Vec3d(pos.getX() + x, pos.getY() + y, pos.getZ() + z), side, pos, false));
    }

    public boolean isBarVisible(ItemStack stack) { return stack.isItemDamaged(); }
    /** From 0 to 13. */
    public int getBarWidth(ItemStack stack) { return Math.round(13 - 13f * stack.getItemDamage() / Math.max(1, stack.getMaxDamage())); }
    public int getBarColor(ItemStack stack) { return super.getRGBDurabilityForDisplay(stack); }
    @Override public final boolean showDurabilityBar(ItemStack stack) { return isBarVisible(stack); }
    @Override public final double getDurabilityForDisplay(ItemStack stack) { return 1 - getBarWidth(stack) / 13.0; }
    @Override public final int getRGBDurabilityForDisplay(ItemStack stack) { return getBarColor(stack); }
    /** The item lay in the world and was destroyed there. */
    public void onDestroyed(EntityItem entity) {}
}
