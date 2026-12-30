package dev.siliconics.quantum;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.whole.Glow;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BlockPlaceContext;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.BlockStateProperties;
import dev.siliconics.mc.DoubleBlockHalf;
import dev.siliconics.mc.ItemInteractionResult;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.StateDefinition;
import dev.siliconics.mc.States;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.Block;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

/** A machine two blocks tall. The lower block holds everything and draws the whole of it. */
public final class CryostatBlock extends MachineBlock {
    public static final PropertyEnum<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

    CryostatBlock(BlockProperties properties, Supplier<? extends BlockEntityType<?>> type) {
        super(properties, type, null);
        registerDefaultState(getDefaultState().withProperty(HALF, DoubleBlockHalf.LOWER).withProperty(ShellBlocks.FORMED, false).withProperty(Glow.WARN, false));
    }

    private static boolean upper(IBlockState state) { return state.getValue(HALF) == DoubleBlockHalf.UPPER; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(HALF, ShellBlocks.FORMED, Glow.WARN);
    }
    // Both do not fit in a block on this line. The lower half keeps them for both.
    @Override protected Set<IProperty<?>> shown() { return Set.of(ShellBlocks.FORMED, Glow.WARN); }
    @Override protected BlockPos keeper(IBlockState state, BlockPos pos) { return upper(state) ? pos.down() : pos; }

    @Override public @Nullable IBlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        World level = context.getLevel();
        return pos.getY() < (Levels.getMaxBuildHeight(level) - 1) && States.canBeReplaced(level.getBlockState(pos.up()), context) ? super.getStateForPlacement(context) : null;
    }

    @Override public void setPlacedBy(World level, BlockPos pos, IBlockState state, @Nullable EntityLivingBase by, ItemStack stack) {
        level.setBlockState(pos.up(), state.withProperty(HALF, DoubleBlockHalf.UPPER), 3);
        super.setPlacedBy(level, pos, state, by, stack);
    }

    @Override public @Nullable TileEntity newBlockEntity(BlockPos pos, IBlockState state) { return upper(state) ? null : super.newBlockEntity(pos, state); }

    @Override protected IBlockState updateShape(IBlockState state, EnumFacing toNeighbour, IBlockState neighbour, World level, BlockPos pos, BlockPos neighbourPos) {
        EnumFacing other = upper(state) ? EnumFacing.DOWN : EnumFacing.UP;
        if (toNeighbour == other && !(States.is(neighbour, this) && neighbour.getValue(HALF) != state.getValue(HALF))) return Blocks.AIR.getDefaultState();
        return super.updateShape(state, toNeighbour, neighbour, level, pos, neighbourPos);
    }

    @Override public IBlockState playerWillDestroy(World level, BlockPos pos, IBlockState state, EntityPlayer player) {
        // In creative mode nothing drops, so the lower block has to go before the update would drop it.
        if (!level.isRemote && player.isCreative() && upper(state) && States.is(level.getBlockState(pos.down()), this)) {
            level.setBlockState(pos.down(), Blocks.AIR.getDefaultState(), 35);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /** The capacitor and the shell are built against it, so a held block is placed and does not open its screen. */
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, IBlockState state, World level, BlockPos pos, EntityPlayer player, EnumHand hand, BlockHitResult hit) {
        return stack.getItem() instanceof ItemBlock ? ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION : super.useItemOn(stack, state, level, pos, player, hand, hit);
    }
    @Override protected EnumActionResult useWithoutItem(IBlockState state, World level, BlockPos pos, EntityPlayer player, BlockHitResult hit) {
        BlockPos main = upper(state) ? pos.down() : pos;
        IBlockState at = level.getBlockState(main);
        return States.is(at, this) && !upper(at) ? super.useWithoutItem(at, level, main, player, hit) : EnumActionResult.PASS;
    }
}
