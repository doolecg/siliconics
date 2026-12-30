package dev.siliconics.whole;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.core.whole.Plan;
import dev.siliconics.mc.BaseBlock;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.CollisionContext;
import dev.siliconics.mc.EntityBlock;
import dev.siliconics.mc.ItemInteractionResult;
import dev.siliconics.mc.Shapes;
import dev.siliconics.mc.StateDefinition;
import dev.siliconics.mc.States;
import dev.siliconics.mc.VoxelShape;
import java.util.Set;
import net.minecraft.block.Block;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import org.jspecify.annotations.Nullable;

/** What a structure is mostly built of. Part 0 stands alone. In a whole structure a frame shows the piece of the model with its number. */
public abstract class FrameBlock extends BaseBlock implements EntityBlock {
    public static final PropertyEnum<EnumFacing> FACING = MachineBlock.FACING;

    public final Structure structure;
    private final VoxelShape[] shapes;

    private FrameBlock(BlockProperties properties, Structure structure) {
        super(properties);
        this.structure = structure;
        shapes = new VoxelShape[(structure.plan.frames() + 1) * 4];
        for (int part = 1; part <= structure.plan.frames(); part++) for (int q = 0; q < 4; q++) shapes[part * 4 + q] = shape(structure.plan.frame(part), q);
        registerDefaultState(getDefaultState().withProperty(part(), 0).withProperty(FACING, EnumFacing.NORTH).withProperty(MachineBlock.LIT, false).withProperty(Glow.WARN, false));
    }

    /** The property that numbers the frames. The game asks for it before the constructor has run. */
    abstract PropertyInteger part();

    static VoxelShape shape(Plan.Place place, int quarters) {
        Plan.Box b = Plan.turned(place.box(), quarters);
        return States.box(b.x0(), b.y0(), b.z0(), b.x1(), b.y1(), b.z1());
    }

    public static final class Tunnel extends FrameBlock {
        public static final PropertyInteger PART = PropertyInteger.create("part", 0, Structure.TUNNEL.plan.frames());
        /** Whether the core is a receiver, whose lights have another colour. */
        public static final PropertyBool RECEIVER = PropertyBool.create("receiver");
        Tunnel(BlockProperties properties) { super(properties, Structure.TUNNEL); registerDefaultState(getDefaultState().withProperty(RECEIVER, false)); }
        @Override PropertyInteger part() { return PART; }
        @Override protected Set<IProperty<?>> shown() { return Set.of(PART, MachineBlock.LIT, Glow.WARN, RECEIVER); }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> b) { super.createBlockStateDefinition(b); b.add(RECEIVER); }
        @Override IBlockState piece(int part, EnumFacing facing, IBlockState core) { return super.piece(part, facing, core).withProperty(RECEIVER, core.getBlock() == Wholes.RECEIVER.get()); }
    }

    public static final class Reactor extends FrameBlock {
        public static final PropertyInteger PART = PropertyInteger.create("part", 0, Structure.REACTOR.plan.frames());
        Reactor(BlockProperties properties) { super(properties, Structure.REACTOR); }
        @Override PropertyInteger part() { return PART; }
        @Override protected Set<IProperty<?>> shown() { return Set.of(PART, MachineBlock.LIT, Glow.WARN); }
    }

    IBlockState piece(int part, EnumFacing facing, IBlockState core) { return Glow.of(core).on(getDefaultState().withProperty(part(), part).withProperty(FACING, facing)); }

    /** Where the core of its structure stands, or null for a frame that stands alone. */
    @Nullable BlockPos core(IBlockState state, BlockPos pos) {
        int part = state.getValue(part());
        return part == 0 ? null : Structure.core(pos, state.getValue(FACING), structure.plan.frame(part).at());
    }
    private @Nullable CoreEntity entity(World level, IBlockState state, BlockPos pos) {
        BlockPos core = core(state.getActualState(level, pos), pos);
        return core != null && level.isBlockLoaded(core) && level.getTileEntity(core) instanceof CoreEntity c ? c : null;
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> b) { b.add(part(), FACING, MachineBlock.LIT, Glow.WARN); }
    @Override protected IBlockState rotate(IBlockState s, Rotation r) { return s.withProperty(FACING, r.rotate(s.getValue(FACING))); }
    @Override protected IBlockState mirror(IBlockState s, Mirror m) { return States.rotate(s, m.toRotation(s.getValue(FACING))); }
    @Override public @Nullable TileEntity newBlockEntity(BlockPos pos, IBlockState state) { return new PieceEntity(pos); }

    @Override protected void onRemove(IBlockState state, World level, BlockPos pos, IBlockState now, boolean moved) {
        if (!States.is(state, now.getBlock()) && !level.isRemote && entity(level, state, pos) instanceof CoreEntity c) c.look();
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, IBlockState state, World level, BlockPos pos, EntityPlayer player, EnumHand hand, BlockHitResult hit) {
        return player instanceof EntityPlayerMP p && entity(level, state, pos) instanceof CoreEntity c && c.take(p, stack) ? ItemInteractionResult.SUCCESS : super.useItemOn(stack, state, level, pos, player, hand, hit);
    }
    @Override protected EnumActionResult useWithoutItem(IBlockState state, World level, BlockPos pos, EntityPlayer player, BlockHitResult hit) {
        if (state.getActualState(level, pos).getValue(part()) == 0) return EnumActionResult.PASS;
        if (player instanceof EntityPlayerMP p && entity(level, state, pos) instanceof CoreEntity c) c.use(p);
        return EnumActionResult.SUCCESS;
    }

    @Override protected VoxelShape getShape(IBlockState state, IBlockAccess level, BlockPos pos, CollisionContext context) {
        IBlockState at = state.getActualState(level, pos);
        int part = at.getValue(part());
        return part == 0 ? Shapes.block() : shapes[part * 4 + Structure.quarters(at.getValue(FACING))];
    }
}
