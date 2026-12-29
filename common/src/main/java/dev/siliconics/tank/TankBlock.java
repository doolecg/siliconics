package dev.siliconics.tank;

import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.ItemInteractionResult;
import dev.siliconics.mc.ItemUtils;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.RandomSource;
import dev.siliconics.mc.States;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/** A block of glass that holds a fluid or a chemical. */
public final class TankBlock extends MachineBlock {
    TankBlock(BlockProperties properties) { super(properties, () -> Tanks.TYPE.get(), null); }

    @Override protected boolean skipRendering(IBlockState state, IBlockState beside, EnumFacing side) { return States.is(beside, this) || super.skipRendering(state, beside, side); }
    @Override protected float getShadeBrightness(IBlockState state, IBlockAccess level, BlockPos pos) { return 1; }
    @Override protected boolean propagatesSkylightDown(IBlockState state, IBlockAccess level, BlockPos pos) { return true; }

    /** The tank asked for this, to share out what moved and show the new level. */
    @Override protected void tick(IBlockState state, WorldServer level, BlockPos pos, RandomSource random) {
        if (level.getTileEntity(pos) instanceof TankEntity tank) tank.pool().settle();
    }

    @Override protected boolean hasAnalogOutputSignal(IBlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(IBlockState state, World level, BlockPos pos) {
        return level.getTileEntity(pos) instanceof TankEntity tank ? tank.pool().signal() : 0;
    }

    /** A full container is emptied into the tank and an empty one is filled from it. */
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, IBlockState state, World level, BlockPos pos, EntityPlayer player, EnumHand hand, BlockHitResult hit) {
        if (!TankEntity.container(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!(player instanceof EntityPlayerMP p) || !(level.getTileEntity(pos) instanceof TankEntity tank)) return ItemInteractionResult.SUCCESS;
        if (!tank.allows(p, Right.MANAGE)) { Players.displayClientMessage(p, Text.of("refused.manage"), true); return ItemInteractionResult.SUCCESS; }
        ItemStack left = tank.use(stack);
        if (left != null) player.setHeldItem(hand, ItemUtils.createFilledResult(stack, player, left));
        return ItemInteractionResult.SUCCESS;
    }
}
