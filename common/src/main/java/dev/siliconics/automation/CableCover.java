package dev.siliconics.automation;

import dev.siliconics.Text;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CableWall;
import dev.siliconics.cable.Cables;
import dev.siliconics.mc.BaseBlockItem;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BlockPlaceContext;
import dev.siliconics.mc.CollisionContext;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ItemProperties;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.SoundEvents;
import dev.siliconics.mc.TooltipContext;
import dev.siliconics.mc.TooltipFlag;
import dev.siliconics.mc.UseOnContext;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;

/** A steel frame for a wall. It is placed like a block, or put round cables that are there already, and a full block then disguises it. */
public final class CableCover extends BaseBlockItem {
    CableCover(ItemProperties properties) { super(Cables.BLOCK.get(), properties); }

    /** Forge calls this by its name before the block is used. A frame round cables takes the block in the other hand as its look at once. */
    public EnumActionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        World level = context.getLevel();
        EntityPlayer player = context.getPlayer();
        if (player == null || !(level.getTileEntity(context.getClickedPos()) instanceof CableEntity c) || c.framed()) return EnumActionResult.PASS;
        if (c.conduit()) {
            if (player instanceof EntityPlayerMP p) Players.displayClientMessage(p, Text.of("cover.taken"), true);
            return EnumActionResult.FAIL;
        }
        if (player instanceof EntityPlayerMP p) {
            if (!CableWall.may(p, c)) return EnumActionResult.FAIL;
            c.frame();
            if (!p.isCreative()) stack.shrink(1);
            Levels.playSound(level, null, c.getPos(), SoundEvents.ITEM_FRAME_PLACE, SoundCategory.BLOCKS, 1, 0.8f);
            EnumHand other = context.getHand() == EnumHand.MAIN_HAND ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND;
            IBlockState look = CableWall.look(p.getHeldItem(other), level, c.getPos(), p, other, new BlockHitResult(context.getClickLocation(), context.getClickedFace(), c.getPos(), false));
            if (look != null) CableWall.disguise(p, c, p.getHeldItem(other), look);
        }
        return EnumActionResult.SUCCESS;
    }

    /** The block of the cables has no body until something is in it, but a frame has. */
    @Override protected boolean canPlace(BlockPlaceContext context, IBlockState state) {
        return Levels.isUnobstructed(context.getLevel(), Blocks.STONE.getDefaultState(), context.getClickedPos(), context.getPlayer() == null ? CollisionContext.empty() : CollisionContext.of(context.getPlayer()));
    }
    @Override protected boolean placeBlock(BlockPlaceContext context, IBlockState state) {
        if (!super.placeBlock(context, state) || !(context.getLevel().getTileEntity(context.getClickedPos()) instanceof CableEntity c)) return false;
        c.frame();
        if (context.getPlayer() instanceof EntityPlayerMP p) c.owner(p.getUniqueID());
        return true;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        lines.accept(Component.translatable(getTranslationKey() + ".hint").withStyle(TextFormatting.GRAY));
    }
}
