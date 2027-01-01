package dev.siliconics.cable;

import net.minecraft.world.level.block.Blocks;
import dev.siliconics.core.Side;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.Networks;
import dev.siliconics.security.Protection;
import dev.siliconics.sound.Sounds;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import dev.siliconics.mc.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** The one block that holds all cables and parts. Outline, clicks and breaking go to the piece pointed at. */
public final class CableBlock extends Block implements dev.siliconics.mc.Interactive, EntityBlock, LiquidBlockContainer {
    @Override public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return interact(state, level, pos, player, hand, hit);
    }
    /** Set while it is a frame that no light comes through. */
    public static final BooleanProperty SOLID = BooleanProperty.create("solid");

    public CableBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(SOLID, false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(SOLID); }

    /** Whether a cable may go through this block. */
    public static boolean canPass(Level level, BlockPos pos) {
        if (!level.isInWorldBounds(pos) || !level.isLoaded(pos)) return false;
        BlockState s = level.getBlockState(pos);
        return s.isAir() || s.getBlock() instanceof CableBlock || s.canBeReplaced() && s.getFluidState().isEmpty();
    }

    private static @Nullable CableEntity at(BlockGetter level, BlockPos pos) { return level.getBlockEntity(pos) instanceof CableEntity c ? c : null; }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new CableEntity(pos, state); }

    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        CableEntity c = at(level, pos);
        if (c == null) return Shapes.block();
        if (context instanceof EntityCollisionContext e && e.getEntity() instanceof Player p) {
            CableEntity.Target t = c.target(p);
            if (t != null) return t.shape();
        }
        return c.shape();
    }
    @Override public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { CableEntity c = at(level, pos); return c == null ? Shapes.empty() : c.shape(); }
    @Override public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) { return Shapes.empty(); }
    /** Cuts what the cable carried when it is replaced by another block, while its block entity is still there. */
    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!moved && !state.is(now.getBlock()) && level.getBlockEntity(pos) instanceof CableEntity c) c.preRemoveSideEffects(pos, state);
        super.onRemove(state, level, pos, now, moved);
    }
    @Override public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) { return !state.getValue(SOLID); }
    @Override public int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) { return state.getValue(SOLID) ? 15 : 0; }

    @Override public ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        CableEntity c = at(level, pos);
        if (c != null && c.framed()) {
            BlockState look = CableWall.look(stack, level, pos, player, hand, hit);
            if (look != null && !look.hasBlockEntity() && player instanceof ServerPlayer p && CableWall.applyMaterial(p, c, stack, hand, hit)) {
                return ItemInteractionResult.SUCCESS;
            }
            // The same block again is meant for the place next to it.
            if (look == null || c.cover() != null && c.cover().is(look.getBlock()) && (!look.hasBlockEntity() || ItemStack.isSameItemSameTags(c.coverStack(), stack))) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (player instanceof ServerPlayer p) return CableWall.disguise(p, c, stack, look) ? ItemInteractionResult.SUCCESS : ItemInteractionResult.FAIL;
            return ItemInteractionResult.SUCCESS;
        }
        CableEntity.Target t = c == null ? null : c.target(player);
        if (t == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (t.strand() != null && stack.getItem() instanceof net.minecraft.world.item.DyeItem) return Crimper.dye(stack, c, t.strand(), player);
        if (t.part() == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player instanceof ServerPlayer p) return t.part().use(p, stack, hit) ? ItemInteractionResult.SUCCESS : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        return t.part().wants(player, stack) ? ItemInteractionResult.SUCCESS : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        CableEntity c = at(level, pos);
        CableEntity.Target t = c == null ? null : c.target(player);
        if (t == null || t.part() == null) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) return t.part().use(p, ItemStack.EMPTY, hit) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        return t.part().wants(player, ItemStack.EMPTY) ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    @Override public void attack(BlockState state, Level level, BlockPos pos, Player player) {
        CableEntity c = at(level, pos);
        CableEntity.Target t = c == null ? null : c.target(player);
        if (t != null && t.part() != null && player instanceof ServerPlayer p) t.part().hit(p);
    }

    /** Forge calls this by its name in place of removing the block. Only the piece pointed at goes. Returns true if the block is gone. */
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        CableEntity c = at(level, pos);
        if (c == null) return level.setBlock(pos, fluid.createLegacyBlock(), 11);
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer p)) return false;
        CableEntity.Target t = c.target(player);
        if (t == null) return false;
        breakPiece(server, c, t, p, false);
        return false;
    }

    /** Forge calls this by its name. Blocks with joined textures ask it what they stand beside, which is the cover if there is one. */
    public BlockState getAppearance(BlockState state, BlockAndTintGetter level, BlockPos pos, Direction side, @Nullable BlockState queryState, @Nullable BlockPos queryPos) {
        CableEntity c = at(level, pos);
        return c == null || c.cover() == null ? state : c.cover();
    }

    /** Takes out one strand or part, after checking the player's right to do so. */
    public static boolean breakPiece(ServerLevel level, CableEntity c, CableEntity.Target t, ServerPlayer player, boolean careful) {
        if (c.framed()) {
            if (Protection.protects() && !Protection.mayRewire(player, c)) { Laying.warn(player, "siliconics.refused.rewire"); return false; }
            c.uncover(!careful, !player.isCreative());
            return true;
        }
        Networks n = Networks.of(level.getServer());
        long device = t.part() != null ? t.part().device().id() : t.strand() != null && n.run(t.strand().run()) != null ? n.run(t.strand().run()).plugs().get(0).device() : 0;
        // A tool that lifts a part out with its settings is rewiring, whether or not blocks are protected.
        boolean guarded = (careful || Protection.protects()) && (t.part() == null || !t.part().removableBy(player));
        boolean refused = device != 0 ? !n.allows(player, device, Right.REWIRE) : t.part() == null && t.strand() == null && !Protection.mayRewire(player, c);
        if (guarded && refused) {
            Laying.warn(player, "siliconics.refused.rewire");
            level.sendBlockUpdated(c.getBlockPos(), c.getBlockState(), c.getBlockState(), 3);
            return false;
        }
        boolean drop = !player.isCreative();
        if (t.part() != null) c.remove(t.part(), careful, drop);
        else if (t.strand() != null) {
            n.cut(t.strand().run(), level, c.getBlockPos(), drop);
            Sounds.play(level, c.getBlockPos(), Sounds.UNPLUG);
        }
        else if (c.conduit()) { c.conduit(false); if (drop) popResource(level, c.getBlockPos(), new ItemStack(Cables.CONDUIT.get())); }
        return true;
    }

    /** Forge calls these two by their names. A conduit stands through a blast, and so drops nothing from it. */
    public boolean canDropFromExplosion(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return !(level.getBlockEntity(pos) instanceof CableEntity c && c.conduit());
    }
    public void onBlockExploded(BlockState state, Level level, BlockPos pos, Explosion explosion) {
        CableEntity c = at(level, pos);
        if (c != null && c.conduit()) return;
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        wasExploded(level, pos, explosion);
    }

    @Override public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        CableEntity c = at(level, pos);
        if (c != null && !level.isClientSide()) for (CablePart p : List.copyOf(c.parts())) p.neighbourChanged();
    }

    @Override public boolean isSignalSource(BlockState state) { return true; }
    /** {@code direction} points from the block that asks to this one. */
    @Override public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        CableEntity c = at(level, pos);
        CablePart p = c == null ? null : c.part(Side.ALL[direction.getOpposite().ordinal()]);
        return p == null ? 0 : p.signal();
    }
    @Override public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) { return getSignal(state, level, pos, direction); }

    @Override public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        CableEntity c = at(level, pos);
        if (c == null) return ItemStack.EMPTY;
        if (c.framed()) return c.cover() == null ? CableEntity.coverItem.get() : c.coverStack();
        if (!c.strands().isEmpty()) return CableItem.stack(c.strands().get(0).type(), c.strands().get(0).colour(), 1);
        return c.parts().isEmpty() ? ItemStack.EMPTY : new ItemStack(c.parts().iterator().next().kind.item().get());
    }

    /** On this line water and lava wash away any block that is not solid, so they are kept out of it instead. */
    @Override public boolean canPlaceLiquid(BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) { return false; }
    @Override public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) { return false; }
}
