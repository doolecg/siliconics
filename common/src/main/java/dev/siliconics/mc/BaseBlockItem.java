package dev.siliconics.mc;

import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.jspecify.annotations.Nullable;

/** Base of the items that place the mod's blocks. */
public class BaseBlockItem extends ItemBlock {
    public BaseBlockItem(Block block, ItemProperties p) { super(block); setMaxStackSize(p.stack); }
    @Override public String getTranslationKey(ItemStack stack) { return getTranslationKey(); }
    public Component getName(ItemStack stack) { return Component.translatable(getTranslationKey()); }
    @Override public String getItemStackDisplayName(ItemStack stack) { return getName(stack).coded(); }
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {}
    @SideOnly(Side.CLIENT) @Override public final void addInformation(ItemStack stack, @Nullable World level, List<String> out, ITooltipFlag flag) { BaseItem.hover(stack, level, out, flag, this::appendHoverText); }

    public boolean isBarVisible(ItemStack stack) { return false; }
    /** From 0 to 13. */
    public int getBarWidth(ItemStack stack) { return 0; }
    public int getBarColor(ItemStack stack) { return 0; }
    @Override public final boolean showDurabilityBar(ItemStack stack) { return isBarVisible(stack); }
    @Override public final double getDurabilityForDisplay(ItemStack stack) { return 1 - getBarWidth(stack) / 13.0; }
    @Override public final int getRGBDurabilityForDisplay(ItemStack stack) { return getBarColor(stack); }

    protected boolean canPlace(BlockPlaceContext context, IBlockState state) { return true; }
    protected boolean placeBlock(BlockPlaceContext context, IBlockState state) { return context.getLevel().setBlockState(context.getClickedPos(), state, 11); }
    @Override public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World level, BlockPos pos, EnumFacing side, float x, float y, float z, IBlockState state) {
        BlockPlaceContext context = BlockPlaceContext.at(level, player, player.getHeldItemMainhand() == stack ? EnumHand.MAIN_HAND : EnumHand.OFF_HAND, stack, pos, side, new Vec3d(pos.getX() + x, pos.getY() + y, pos.getZ() + z));
        // A block that finds no way to stand here answers null when it is asked for its state.
        IBlockState wanted = block instanceof BaseBlock own ? own.getStateForPlacement(context) : state;
        if (wanted == null || !canPlace(context, wanted) || !placeBlock(context, wanted)) return false;
        IBlockState now = level.getBlockState(pos);
        if (now.getBlock() == block) {
            setTileEntityNBT(level, player, pos, stack);
            block.onBlockPlacedBy(level, pos, now, player, stack);
            if (player instanceof EntityPlayerMP p) net.minecraft.advancements.CriteriaTriggers.PLACED_BLOCK.trigger(p, pos, stack);
        }
        return true;
    }
}
