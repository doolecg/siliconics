package dev.siliconics.block;

import dev.siliconics.Reg;
import dev.siliconics.mc.BaseBlock;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BlockPlaceContext;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.BlockStateProperties;
import dev.siliconics.mc.CollisionContext;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.EntityBlock;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.FluidState;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.LiquidBlockContainer;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.Players;
import dev.siliconics.mc.Shapes;
import dev.siliconics.mc.StateDefinition;
import dev.siliconics.mc.States;
import dev.siliconics.mc.Tiles;
import dev.siliconics.mc.VoxelShape;
import dev.siliconics.security.Protection;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

/** A block with a front, an on state and a {@link MachineEntity}. */
public class MachineBlock extends BaseBlock implements EntityBlock, LiquidBlockContainer {
    public static final PropertyEnum<EnumFacing> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final PropertyBool LIT = BlockStateProperties.LIT;

    private final Supplier<? extends BlockEntityType<?>> type;
    private final @Nullable VoxelShape[] shapes;

    /** @param shape the shape while facing north, or null for a full block */
    public MachineBlock(BlockProperties properties, Supplier<? extends BlockEntityType<?>> type, @Nullable VoxelShape shape) {
        super(properties);
        this.type = type;
        this.shapes = new VoxelShape[4];
        if (shape != null) for (EnumFacing d : EnumFacing.Plane.HORIZONTAL) shapes[d.getHorizontalIndex()] = turn(shape, d);
        registerDefaultState(stateDefinition.any().withProperty(FACING, EnumFacing.NORTH).withProperty(LIT, false));
    }

    /** Steel casing: pickaxe, quick to break, resists explosions like iron. */
    public static BlockProperties steel() { return BlockProperties.of().strength(2.5f, 6).sound(SoundType.METAL); }

    /** Turns a shape that faces north to face {@code to}. */
    public static VoxelShape turn(VoxelShape north, EnumFacing to) {
        VoxelShape out = Shapes.empty();
        for (var b : north.toAabbs()) {
            var t = switch (to) {
                case SOUTH -> new AxisAlignedBB(1 - b.maxX, b.minY, 1 - b.maxZ, 1 - b.minX, b.maxY, 1 - b.minZ);
                case EAST -> new AxisAlignedBB(1 - b.maxZ, b.minY, b.minX, 1 - b.minZ, b.maxY, b.maxX);
                case WEST -> new AxisAlignedBB(b.minZ, b.minY, 1 - b.maxX, b.maxZ, b.maxY, 1 - b.minX);
                default -> b;
            };
            out = Shapes.or(out, Shapes.create(t));
        }
        return out;
    }

    /** Registers a machine block, its item and its block entity under one name. */
    public static <E extends MachineEntity> Machine<E> machine(String name, Reg.EntityFactory<E> entity, @Nullable VoxelShape shape) {
        @SuppressWarnings("unchecked") Reg.Entry<BlockEntityType<E>>[] type = new Reg.Entry[1];
        Reg.Entry<MachineBlock> block = Reg.block(name, p -> new MachineBlock(p, () -> type[0].get(), shape), () -> shape == null ? steel() : steel().noOcclusion());
        type[0] = Reg.entity(name, entity, block);
        return new Machine<>(block, type[0]);
    }
    public record Machine<E extends MachineEntity>(Reg.Entry<MachineBlock> block, Reg.Entry<BlockEntityType<E>> entity) {}

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> b) { b.add(FACING, LIT); }
    @Override public IBlockState getStateForPlacement(BlockPlaceContext c) { return getDefaultState().withProperty(FACING, c.getHorizontalDirection().getOpposite()); }
    @Override protected IBlockState rotate(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected IBlockState mirror(IBlockState s, Mirror m) { return States.rotate(s, m.toRotation(s.getValue(FACING))); }
    @Override protected VoxelShape getShape(IBlockState s, IBlockAccess level, BlockPos pos, CollisionContext context) {
        VoxelShape own = shapes[s.getValue(FACING).getHorizontalIndex()];
        return own == null ? super.getShape(s, level, pos, context) : own;
    }

    @Override public @Nullable TileEntity newBlockEntity(BlockPos pos, IBlockState state) { return type.get().create(pos, state); }

    /** The block entity's own removal: runs when this block is replaced by another, while the block entity is still there. */
    @Override protected void onRemove(IBlockState state, World level, BlockPos pos, IBlockState now, boolean moved) {
        if (!moved && !States.is(state, now.getBlock()) && level.getTileEntity(pos) instanceof MachineEntity m) m.preRemoveSideEffects(pos, state);
        super.onRemove(state, level, pos, now, moved);
    }

    @Override public void setPlacedBy(World level, BlockPos pos, IBlockState state, @Nullable EntityLivingBase by, ItemStack stack) {
        super.setPlacedBy(level, pos, state, by, stack);
        if (by instanceof EntityPlayer p && level.getTileEntity(pos) instanceof MachineEntity m) m.owner(p.getUniqueID());
    }

    @Override protected EnumActionResult useWithoutItem(IBlockState state, World level, BlockPos pos, EntityPlayer player, BlockHitResult hit) {
        if (!(level.getTileEntity(pos) instanceof MachineEntity m) || !(m instanceof MenuProvider)) return EnumActionResult.PASS;
        if (player instanceof EntityPlayerMP p) m.open(p);
        return EnumActionResult.SUCCESS;
    }

    /** Forge calls this by its name in place of removing the block. Returns true if the block is gone. */
    public boolean onDestroyedByPlayer(IBlockState state, World level, BlockPos pos, EntityPlayer player, boolean willHarvest, FluidState fluid) {
        if (level.isRemote) return level.setBlockState(pos, fluid.createLegacyBlock(), 11);
        if (player instanceof EntityPlayerMP p && level.getTileEntity(pos) instanceof MachineEntity m && !Protection.mayBreak(p, m)) {
            Players.displayClientMessage(p, Component.translatable("siliconics.refused.rewire"), true);
            level.notifyBlockUpdate(pos, state, state, 3);
            return false;
        }
        return Levels.removeBlock(level, pos, false);
    }

    /** Shows whether the machine runs, without resetting its block entity. Returns true if that changed. */
    public static boolean lit(TileEntity be, boolean on) {
        IBlockState s = Tiles.getBlockState(be);
        if (be.getWorld() == null || !States.hasProperty(s, LIT) || s.getValue(LIT) == on) return false;
        be.getWorld().setBlockState(be.getPos(), s.withProperty(LIT, on), 3);
        return true;
    }

    /** On this line water and lava wash away any block that is not solid, so they are kept out of it instead. */
    @Override public boolean canPlaceLiquid(@Nullable EntityPlayer player, IBlockAccess level, BlockPos pos, IBlockState state, Fluid fluid) { return false; }
    @Override public boolean placeLiquid(World level, BlockPos pos, IBlockState state, FluidState fluid) { return false; }
}
