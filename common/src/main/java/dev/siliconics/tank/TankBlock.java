package dev.siliconics.tank;

import dev.siliconics.mc.ItemInteractionResult;
import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.core.security.Right;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** A block of glass that holds a fluid or a chemical. */
public final class TankBlock extends MachineBlock {
    TankBlock(Properties properties) { super(properties, () -> Tanks.TYPE.get(), false, null); }

    @Override public boolean skipRendering(BlockState state, BlockState beside, Direction side) { return beside.is(this) || super.skipRendering(state, beside, side); }
    @Override public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return 1; }
    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return true; }

    /** The tank asked for this, to share out what moved and show the new level. */
    @Override public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof TankEntity tank) tank.pool().settle();
    }

    @Override public boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TankEntity tank ? tank.pool().signal() : 0;
    }

    /** A full container is emptied into the tank and an empty one is filled from it. */
    @Override public ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!TankEntity.container(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!(player instanceof ServerPlayer p) || !(level.getBlockEntity(pos) instanceof TankEntity tank)) return ItemInteractionResult.SUCCESS;
        if (!tank.allows(p, Right.MANAGE)) { p.displayClientMessage(Text.of("refused.manage"), true); return ItemInteractionResult.SUCCESS; }
        ItemStack left = tank.use(stack);
        if (left != null) player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, left));
        return ItemInteractionResult.SUCCESS;
    }
}
