package dev.siliconics.far;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BlockPlaceContext;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.BlockStateProperties;
import dev.siliconics.mc.CollisionContext;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.DoubleBlockHalf;
import dev.siliconics.mc.FluidState;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Shapes;
import dev.siliconics.mc.StateDefinition;
import dev.siliconics.mc.States;
import dev.siliconics.mc.VoxelShape;
import dev.siliconics.security.Protection;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

/** A dish on a mast, two blocks tall. The lower block holds everything. The upper block is the antenna. */
public final class DishBlock extends MachineBlock {
    public static final PropertyEnum<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    /** Where the antenna points, in sixteenths of a turn clockwise from north. */
    public static final PropertyInteger TURN = PropertyInteger.create("turn", 0, 15);
    /** Where the cabinet on the foot ends, in sixteenths of a block. */
    static final double CABINET_TOP = 10;
    // The cabinet is given by the plate that wires plug into, which lies a little inside its frame.
    private static final VoxelShape FOOT = Shapes.or(States.box(3, 0, 3, 13, 2, 13), States.box(3.5, 2, 3.5, 12.5, CABINET_TOP, 12.5), States.box(4, CABINET_TOP, 4, 12, 10.6, 12),
            States.box(6, 2, 6, 10, 14, 10), States.box(5.4, 14, 5.4, 10.6, 16, 10.6));
    private static final VoxelShape HEAD = States.box(1, 0, 1, 15, 15, 15);

    DishBlock(BlockProperties properties, Supplier<? extends BlockEntityType<?>> type) {
        super(properties, type, null);
        registerDefaultState(getDefaultState().withProperty(HALF, DoubleBlockHalf.LOWER).withProperty(TURN, 0));
    }

    private static boolean lower(IBlockState state) { return state.getValue(HALF) == DoubleBlockHalf.LOWER; }

    @Override protected Set<IProperty<?>> shown() { return Set.of(TURN); }
    @Override protected BlockPos keeper(IBlockState state, BlockPos pos) { return lower(state) ? pos : pos.down(); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> b) {
        super.createBlockStateDefinition(b);
        b.add(HALF, TURN);
    }
    @Override public @Nullable IBlockState getStateForPlacement(BlockPlaceContext c) {
        BlockPos above = c.getClickedPos().up();
        return above.getY() < (Levels.getMaxBuildHeight(c.getLevel()) - 1) && States.canBeReplaced(c.getLevel().getBlockState(above), c) ? getDefaultState() : null;
    }
    @Override protected VoxelShape getShape(IBlockState s, IBlockAccess level, BlockPos pos, CollisionContext context) { return lower(s) ? FOOT : HEAD; }
    @Override public @Nullable TileEntity newBlockEntity(BlockPos pos, IBlockState state) { return lower(state) ? super.newBlockEntity(pos, state) : null; }

    @Override public void setPlacedBy(World level, BlockPos pos, IBlockState state, @Nullable EntityLivingBase by, ItemStack stack) {
        super.setPlacedBy(level, pos, state, by, stack);
        level.setBlockState(pos.up(), state.withProperty(HALF, DoubleBlockHalf.UPPER));
    }

    // Either half goes when the other does. Only the lower half has loot, so one dish drops.
    @Override protected IBlockState updateShape(IBlockState state, EnumFacing towards, IBlockState otherState, World level, BlockPos pos, BlockPos other) {
        if (towards == (lower(state) ? EnumFacing.UP : EnumFacing.DOWN) && !(States.is(otherState, this) && otherState.getValue(HALF) != state.getValue(HALF))) return Blocks.AIR.getDefaultState();
        return super.updateShape(state, towards, otherState, level, pos, other);
    }

    @Override public IBlockState playerWillDestroy(World level, BlockPos pos, IBlockState state, EntityPlayer player) {
        // In creative mode the lower half would drop itself when the upper one is broken.
        if (!level.isRemote && player.isCreative() && !lower(state) && States.is(level.getBlockState(pos.down()), this)) level.setBlockState(pos.down(), Blocks.AIR.getDefaultState(), 35);
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override public boolean onDestroyedByPlayer(IBlockState state, World level, BlockPos pos, EntityPlayer player, boolean willHarvest, FluidState fluid) {
        // The upper half holds no block entity, so protection is checked on the lower half.
        if (!level.isRemote && !lower(state) && player instanceof EntityPlayerMP p
                && level.getTileEntity(pos.down()) instanceof MachineEntity m && !Protection.mayBreak(p, m)) {
            Players.displayClientMessage(p, Component.translatable("siliconics.refused.rewire"), true);
            level.notifyBlockUpdate(pos, state, state, 3);
            return false;
        }
        return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
    }

    @Override protected EnumActionResult useWithoutItem(IBlockState state, World level, BlockPos pos, EntityPlayer player, BlockHitResult hit) {
        BlockPos at = lower(state) ? pos : pos.down();
        return super.useWithoutItem(level.getBlockState(at), level, at, player, hit);
    }
}
