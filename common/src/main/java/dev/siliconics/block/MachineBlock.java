package dev.siliconics.block;

import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.LootParams;
import java.util.List;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LiquidBlockContainer;
import dev.siliconics.Reg;
import dev.siliconics.security.Protection;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** A block with a front, an on state and a {@link MachineEntity}. */
public class MachineBlock extends Block implements dev.siliconics.mc.Interactive, EntityBlock, LiquidBlockContainer {
    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return interact(state, level, pos, player, hand, hit);
    }
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    private final Supplier<? extends BlockEntityType<?>> type;
    private final boolean ticks;
    private final @Nullable VoxelShape[] shapes;

    /** @param shape the shape while facing north, or null for a full block */
    public MachineBlock(Properties properties, Supplier<? extends BlockEntityType<?>> type, boolean ticks, @Nullable VoxelShape shape) {
        super(properties);
        this.type = type;
        this.ticks = ticks;
        this.shapes = new VoxelShape[4];
        if (shape != null) for (Direction d : Direction.Plane.HORIZONTAL) shapes[d.get2DDataValue()] = turn(shape, d);
        registerDefaultState(stateDefinition.any().setValue(facing(), Direction.NORTH).setValue(LIT, false));
    }

    /** The property that holds its front. It is asked for while the block is made, so it may only name a constant. */
    protected EnumProperty<Direction> facing() { return FACING; }

    /** Steel casing: pickaxe, quick to break, resists explosions like iron. */
    public static BlockBehaviour.Properties steel() { return BlockBehaviour.Properties.of().strength(2.5f, 6).sound(SoundType.METAL); }

    /** Turns a shape that faces north to face {@code to}. */
    public static VoxelShape turn(VoxelShape north, Direction to) {
        VoxelShape out = net.minecraft.world.phys.shapes.Shapes.empty();
        for (var b : north.toAabbs()) {
            var t = switch (to) {
                case SOUTH -> new net.minecraft.world.phys.AABB(1 - b.maxX, b.minY, 1 - b.maxZ, 1 - b.minX, b.maxY, 1 - b.minZ);
                case EAST -> new net.minecraft.world.phys.AABB(1 - b.maxZ, b.minY, b.minX, 1 - b.minZ, b.maxY, b.maxX);
                case WEST -> new net.minecraft.world.phys.AABB(b.minZ, b.minY, 1 - b.maxX, b.maxZ, b.maxY, 1 - b.minX);
                default -> b;
            };
            out = net.minecraft.world.phys.shapes.Shapes.or(out, net.minecraft.world.phys.shapes.Shapes.create(t));
        }
        return out;
    }

    /** Registers a machine block, its item and its block entity under one name. */
    public static <E extends MachineEntity> Machine<E> machine(String name, Reg.EntityFactory<E> entity, boolean ticks, @Nullable VoxelShape shape) {
        @SuppressWarnings("unchecked") Reg.Entry<BlockEntityType<E>>[] type = new Reg.Entry[1];
        Reg.Entry<MachineBlock> block = Reg.block(name, p -> new MachineBlock(p, () -> type[0].get(), ticks, shape), () -> shape == null ? steel() : steel().noOcclusion());
        type[0] = Reg.entity(name, entity, block);
        return new Machine<>(block, type[0]);
    }
    public record Machine<E extends MachineEntity>(Reg.Entry<MachineBlock> block, Reg.Entry<BlockEntityType<E>> entity) {}

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(facing(), LIT); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) { return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite()); }
    @Override public BlockState rotate(BlockState s, Rotation r) { return s.setValue(facing(), r.rotate(s.getValue(facing()))); }
    @Override public BlockState mirror(BlockState s, Mirror m) { return s.rotate(m.getRotation(s.getValue(facing()))); }
    @Override public VoxelShape getShape(BlockState s, net.minecraft.world.level.BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape own = shapes[s.getValue(FACING).get2DDataValue()];
        return own == null ? super.getShape(s, level, pos, context) : own;
    }

    @Override public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return type.get().create(pos, state); }
    @Override public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> t) {
        return ticks && !level.isClientSide() ? (l, p, s, be) -> { if (be instanceof MachineEntity m) m.serverTick((ServerLevel) l); } : null;
    }

    /** The block entity's own removal: runs when this block is replaced by another, while the block entity is still there. */
    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!moved && !state.is(now.getBlock()) && level.getBlockEntity(pos) instanceof MachineEntity m) m.preRemoveSideEffects(pos, state);
        super.onRemove(state, level, pos, now, moved);
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        super.setPlacedBy(level, pos, state, by, stack);
        if (level.getBlockEntity(pos) instanceof MachineEntity m) m.applyComponentsFromItemStack(stack);
        if (by instanceof Player p && level.getBlockEntity(pos) instanceof MachineEntity m) m.owner(p.getUUID());
    }

    @Override public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof MachineEntity m) || !(m instanceof net.minecraft.world.MenuProvider)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) m.open(p);
        return InteractionResult.SUCCESS;
    }

    /** The dropped item of this block takes what its block entity has for it, such as a charge. */
    @Override public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MachineEntity m) {
            for (ItemStack drop : drops) if (drop.getItem() == asItem()) m.collectInto(drop);
        }
        return drops;
    }

    /** Forge calls this by its name in place of removing the block. Returns true if the block is gone. */
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        if (level.isClientSide()) return level.setBlock(pos, fluid.createLegacyBlock(), 11);
        if (player instanceof ServerPlayer p && level.getBlockEntity(pos) instanceof MachineEntity m && !Protection.mayBreak(p, m)) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("siliconics.refused.rewire"), true);
            level.sendBlockUpdated(pos, state, state, 3);
            return false;
        }
        return level.removeBlock(pos, false);
    }

    /** Shows whether the machine runs, without resetting its block entity. Returns true if that changed. */
    public static boolean lit(BlockEntity be, boolean on) {
        BlockState s = be.getBlockState();
        if (be.getLevel() == null || !s.hasProperty(LIT) || s.getValue(LIT) == on) return false;
        be.getLevel().setBlock(be.getBlockPos(), s.setValue(LIT, on), 3);
        return true;
    }

    /** On this line water and lava wash away any block that is not solid, so they are kept out of it instead. */
    @Override public boolean canPlaceLiquid(BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) { return false; }
    @Override public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) { return false; }
}
