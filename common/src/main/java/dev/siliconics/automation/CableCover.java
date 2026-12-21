package dev.siliconics.automation;

import dev.siliconics.Text;
import dev.siliconics.block.HandTool;
import dev.siliconics.cable.CableBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.security.Protection;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/** Makes a bundle look like the full block held in the other hand. */
public final class CableCover extends HandTool {
    CableCover(Properties properties) { super(properties); }

    @Override protected InteractionResult apply(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        if (player == null || !(level.getBlockEntity(pos) instanceof CableEntity c)) return InteractionResult.PASS;
        ItemStack other = player.getItemInHand(context.getHand() == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        BlockState look = other.getItem() instanceof BlockItem item ? item.getBlock().defaultBlockState() : null;
        boolean fits = look != null && look.getRenderShape() == RenderShape.MODEL && !(look.getBlock() instanceof EntityBlock)
                && !(look.getBlock() instanceof CableBlock) && Block.isShapeFullBlock(look.getCollisionShape(level, pos));
        if (!fits || c.cover() != null || c.conduit()) {
            if (player instanceof ServerPlayer p) p.displayClientMessage(Text.of(c.cover() != null || c.conduit() ? "cover.taken" : "cover.needs_block"), true);
            return InteractionResult.FAIL;
        }
        if (level instanceof ServerLevel server && player instanceof ServerPlayer p) {
            if (!p.mayInteract(server, pos) || !Protection.mayRewire(p, c)) return InteractionResult.FAIL;
            c.cover(look);
            if (!p.isCreative()) {
                stack.shrink(1);
                other.shrink(1);
            }
            server.playSound(null, pos, SoundEvents.ITEM_FRAME_PLACE, SoundSource.BLOCKS, 1, 0.8f);
        }
        return InteractionResult.SUCCESS;
    }
}
