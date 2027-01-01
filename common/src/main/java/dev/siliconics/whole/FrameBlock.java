package dev.siliconics.whole;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.core.whole.Plan;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import dev.siliconics.mc.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** What a structure is mostly built of. Part 0 stands alone. In a whole structure a frame shows the piece of the model with its number. */
public abstract class FrameBlock extends Block implements dev.siliconics.mc.Interactive {
    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return interact(state, level, pos, player, hand, hit);
    }
    public static final EnumProperty<Direction> FACING = MachineBlock.FACING;

    public final Structure structure;
    private final VoxelShape[] shapes;

    private FrameBlock(Properties properties, Structure structure) {
        super(properties);
        this.structure = structure;
        shapes = new VoxelShape[(structure.plan.frames() + 1) * 4];
        for (int part = 1; part <= structure.plan.frames(); part++) for (int q = 0; q < 4; q++) shapes[part * 4 + q] = shape(structure.plan.frame(part), q);
        registerDefaultState(defaultBlockState().setValue(part(), 0).setValue(FACING, Direction.NORTH).setValue(MachineBlock.LIT, false).setValue(Glow.WARN, false));
    }

    /** The property that numbers the frames. The game asks for it before the constructor has run. */
    abstract IntegerProperty part();

    static VoxelShape shape(Plan.Place place, int quarters) {
        Plan.Box b = Plan.turned(place.box(), quarters);
        return Block.box(b.x0(), b.y0(), b.z0(), b.x1(), b.y1(), b.z1());
    }

    public static final class Tunnel extends FrameBlock {
        public static final IntegerProperty PART = IntegerProperty.create("part", 0, Structure.TUNNEL.plan.frames());
        /** Whether the core is a receiver, whose lights have another colour. */
        public static final BooleanProperty RECEIVER = BooleanProperty.create("receiver");
        Tunnel(Properties properties) { super(properties, Structure.TUNNEL); registerDefaultState(defaultBlockState().setValue(RECEIVER, false)); }
        @Override IntegerProperty part() { return PART; }
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { super.createBlockStateDefinition(b); b.add(RECEIVER); }
        @Override BlockState showing(int part, Direction facing, BlockState core) { return super.showing(part, facing, core).setValue(RECEIVER, core.is(Wholes.RECEIVER.get())); }
    }

    public static final class Reactor extends FrameBlock {
        public static final IntegerProperty PART = IntegerProperty.create("part", 0, Structure.REACTOR.plan.frames());
        Reactor(Properties properties) { super(properties, Structure.REACTOR); }
        @Override IntegerProperty part() { return PART; }
    }

    BlockState showing(int part, Direction facing, BlockState core) { return Glow.of(core).on(defaultBlockState().setValue(part(), part).setValue(FACING, facing)); }

    /** Where the core of its structure stands, or null for a frame that stands alone. */
    @Nullable BlockPos core(BlockState state, BlockPos pos) {
        int part = state.getValue(part());
        return part == 0 ? null : Structure.core(pos, state.getValue(FACING), structure.plan.frame(part).at());
    }
    private @Nullable CoreEntity entity(Level level, BlockState state, BlockPos pos) {
        BlockPos core = core(state, pos);
        return core != null && level.isLoaded(core) && level.getBlockEntity(core) instanceof CoreEntity c ? c : null;
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(part(), FACING, MachineBlock.LIT, Glow.WARN); }
    @Override public BlockState rotate(BlockState s, Rotation r) { return s.setValue(FACING, r.rotate(s.getValue(FACING))); }
    @Override public BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(FACING))); }

    @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        // Copied or pushed out of a structure. If it still belongs to one, the core gives it its number back.
        if (!old.is(this) && state.getValue(part()) != 0) level.setBlock(pos, defaultBlockState(), 2);
    }
    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        super.onRemove(state, level, pos, now, moved);
        if (!state.is(now.getBlock()) && (Object) entity(level, state, pos) instanceof CoreEntity c) c.look();
    }

    @Override public ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return player instanceof ServerPlayer p && (Object) entity(level, state, pos) instanceof CoreEntity c && c.take(p, stack) ? ItemInteractionResult.SUCCESS : dev.siliconics.mc.Interactive.super.useItemOn(stack, state, level, pos, player, hand, hit);
    }
    @Override public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (state.getValue(part()) == 0) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p && (Object) entity(level, state, pos) instanceof CoreEntity c) c.use(p);
        return InteractionResult.SUCCESS;
    }

    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int part = state.getValue(part());
        return part == 0 ? Shapes.block() : shapes[part * 4 + Structure.quarters(state.getValue(FACING))];
    }
    // A piece of the model does not fill its block, so it hides no side of its neighbours and leaves no dark corners on them.
    @Override public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) { return state.getValue(part()) == 0 ? Shapes.block() : Shapes.empty(); }
    @Override public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) { return state.getValue(part()) == 0 ? super.getShadeBrightness(state, level, pos) : 1; }
}
