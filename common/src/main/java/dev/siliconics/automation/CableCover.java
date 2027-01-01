package dev.siliconics.automation;

import org.jspecify.annotations.Nullable;
import dev.siliconics.Text;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CableWall;
import dev.siliconics.cable.Cables;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;

/** A steel frame for a wall. It is placed like a block, or put round cables that are there already, and a full block then disguises it. */
public final class CableCover extends BlockItem {
    CableCover(Properties properties) { super(Cables.BLOCK.get(), properties); }

    /** The block is that of the cables, which have items of their own. */
    @Override public void registerBlocks(Map<Block, Item> map, Item item) {}

    /** Forge calls this by its name before the block is used. A frame round cables takes the block in the other hand as its look at once. */
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null || !(level.getBlockEntity(context.getClickedPos()) instanceof CableEntity c) || c.framed()) return InteractionResult.PASS;
        if (c.conduit()) {
            if (player instanceof ServerPlayer p) p.displayClientMessage(Text.of("cover.taken"), true);
            return InteractionResult.FAIL;
        }
        if (player instanceof ServerPlayer p) {
            if (!CableWall.may(p, c)) return InteractionResult.FAIL;
            c.frame();
            if (!p.isCreative()) stack.shrink(1);
            level.playSound(null, c.getBlockPos(), SoundEvents.ITEM_FRAME_PLACE, SoundSource.BLOCKS, 1, 0.8f);
            InteractionHand other = context.getHand() == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
            BlockState look = CableWall.look(p.getItemInHand(other), level, c.getBlockPos(), p, other, new BlockHitResult(context.getClickLocation(), context.getClickedFace(), c.getBlockPos(), false));
            if (look != null) CableWall.disguise(p, c, p.getItemInHand(other), look);
        }
        return InteractionResult.SUCCESS;
    }

    /** The block of the cables has no body until something is in it, but a frame has. */
    @Override protected boolean canPlace(BlockPlaceContext context, BlockState state) {
        return context.getLevel().isUnobstructed(Blocks.STONE.defaultBlockState(), context.getClickedPos(), context.getPlayer() == null ? CollisionContext.empty() : CollisionContext.of(context.getPlayer()));
    }
    @Override protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        if (!super.placeBlock(context, state) || !(context.getLevel().getBlockEntity(context.getClickedPos()) instanceof CableEntity c)) return false;
        c.frame();
        if (context.getPlayer() instanceof ServerPlayer p) c.owner(p.getUUID());
        return true;
    }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level context, List<Component> tooltip, TooltipFlag flag) {
        Consumer<Component> lines = tooltip::add;
        lines.accept(Component.translatable(getDescriptionId() + ".hint").withStyle(ChatFormatting.GRAY));
    }
}
