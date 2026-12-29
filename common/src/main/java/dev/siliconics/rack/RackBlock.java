package dev.siliconics.rack;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BlockPlaceContext;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.BlockStateProperties;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.DoubleBlockHalf;
import dev.siliconics.mc.FluidState;
import dev.siliconics.mc.ItemInteractionResult;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.StateDefinition;
import dev.siliconics.mc.States;
import dev.siliconics.security.Protection;
import net.minecraft.block.Block;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** The two blocks of a server rack. The lower one holds the units. Neither half stands without the other. */
public final class RackBlock extends MachineBlock {
    public static final PropertyEnum<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    RackBlock(BlockProperties properties) {
        super(properties, () -> Rack.ENTITY.get(), null);
        registerDefaultState(getDefaultState().withProperty(HALF, DoubleBlockHalf.LOWER));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(HALF);
    }

    @Override public @Nullable TileEntity newBlockEntity(BlockPos pos, IBlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new RackEntity(pos, state) : new RackTopEntity(pos, state);
    }

    @Override public @Nullable IBlockState getStateForPlacement(BlockPlaceContext c) {
        BlockPos pos = c.getClickedPos();
        return pos.getY() < (Levels.getMaxBuildHeight(c.getLevel()) - 1) && States.canBeReplaced(c.getLevel().getBlockState(pos.up()), c) ? super.getStateForPlacement(c) : null;
    }

    @Override public void setPlacedBy(World level, BlockPos pos, IBlockState state, @Nullable EntityLivingBase by, ItemStack stack) {
        level.setBlockState(pos.up(), state.withProperty(HALF, DoubleBlockHalf.UPPER), 3);
        super.setPlacedBy(level, pos, state, by, stack);
    }

    @Override protected IBlockState updateShape(IBlockState state, EnumFacing to, IBlockState neighbour, World level, BlockPos pos, BlockPos neighbourPos) {
        DoubleBlockHalf half = state.getValue(HALF);
        EnumFacing other = half == DoubleBlockHalf.LOWER ? EnumFacing.UP : EnumFacing.DOWN;
        if (to == other && !(States.is(neighbour, this) && neighbour.getValue(HALF) != half)) return Blocks.AIR.getDefaultState();
        return super.updateShape(state, to, neighbour, level, pos, neighbourPos);
    }

    /** Breaking the upper half breaks the lower one, which holds everything, and the other half follows by itself. */
    @Override public boolean onDestroyedByPlayer(IBlockState state, World level, BlockPos pos, EntityPlayer player, boolean willHarvest, FluidState fluid) {
        if (state.getValue(HALF) == DoubleBlockHalf.LOWER || !(level.getTileEntity(pos.down()) instanceof RackEntity rack)) {
            return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        }
        if (player instanceof EntityPlayerMP p && !Protection.mayBreak(p, rack)) {
            Players.displayClientMessage(p, Component.translatable("siliconics.refused.rewire"), true);
            level.notifyBlockUpdate(pos, state, state, 3);
            return false;
        }
        if (level instanceof WorldServer server) Levels.destroyBlock(server, pos.down(), !player.isCreative(), player);
        return true;
    }

    /** The rack one of whose halves is here, or null. */
    static @Nullable RackEntity rack(World level, BlockPos pos) {
        IBlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof RackBlock ? rack(level, pos, state) : null;
    }
    private static @Nullable RackEntity rack(World level, BlockPos pos, IBlockState state) {
        return level.getTileEntity(state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.down()) instanceof RackEntity rack ? rack : null;
    }
    /** The rack unit a click landed on. */
    private static int place(RackEntity rack, BlockHitResult hit) { return RackEntity.unitAt(hit.getLocation().y - rack.getPos().getY()); }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, IBlockState state, World level, BlockPos pos, EntityPlayer player, EnumHand hand, BlockHitResult hit) {
        if (UnitType.of(stack) == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        RackEntity rack = rack(level, pos, state);
        if (rack == null) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (player instanceof EntityPlayerMP p) {
            String problem = rack.fit(p, stack, place(rack, hit));
            if (problem != null) Players.displayClientMessage(p, Component.translatable(problem), true);
        }
        return ItemInteractionResult.SUCCESS;
    }

    @Override protected EnumActionResult useWithoutItem(IBlockState state, World level, BlockPos pos, EntityPlayer player, BlockHitResult hit) {
        RackEntity rack = rack(level, pos, state);
        if (rack == null) return EnumActionResult.PASS;
        if (player instanceof EntityPlayerMP p) {
            if (!player.isSneaking()) rack.openAt(p, place(rack, hit));
            else {
                String problem = rack.take(p, place(rack, hit));
                if (problem != null) Players.displayClientMessage(p, Component.translatable(problem), true);
            }
        }
        return EnumActionResult.SUCCESS;
    }
}
