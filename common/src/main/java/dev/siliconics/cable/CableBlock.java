package dev.siliconics.cable;

import dev.siliconics.core.Side;
import dev.siliconics.core.security.Right;
import dev.siliconics.mc.BaseBlock;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.mc.BlockProperties;
import dev.siliconics.mc.CollisionContext;
import dev.siliconics.mc.EntityBlock;
import dev.siliconics.mc.EntityCollisionContext;
import dev.siliconics.mc.Fluid;
import dev.siliconics.mc.FluidState;
import dev.siliconics.mc.ItemInteractionResult;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.LiquidBlockContainer;
import dev.siliconics.mc.Shapes;
import dev.siliconics.mc.Stacks;
import dev.siliconics.mc.StateDefinition;
import dev.siliconics.mc.States;
import dev.siliconics.mc.Tiles;
import dev.siliconics.mc.VoxelShape;
import dev.siliconics.network.Networks;
import dev.siliconics.security.Protection;
import dev.siliconics.sound.Sounds;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.block.Block;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.Explosion;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.oredict.DyeUtils;
import org.jspecify.annotations.Nullable;

/** The one block that holds all cables and parts. Outline, clicks and breaking go to the piece pointed at. */
public final class CableBlock extends BaseBlock implements EntityBlock, LiquidBlockContainer {
    /** Set while it is a frame that no light comes through. */
    public static final PropertyBool SOLID = PropertyBool.create("solid");

    public CableBlock(BlockProperties properties) {
        super(properties);
        registerDefaultState(getDefaultState().withProperty(SOLID, false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> builder) { builder.add(SOLID); }

    /** Whether a cable may go through this block. */
    public static boolean canPass(World level, BlockPos pos) {
        if (!Levels.isInWorldBounds(level, pos) || !level.isBlockLoaded(pos)) return false;
        IBlockState s = level.getBlockState(pos);
        return States.isAir(s) || s.getBlock() instanceof CableBlock || States.canBeReplaced(s) && States.getFluidState(s).isEmpty();
    }

    private static @Nullable CableEntity at(IBlockAccess level, BlockPos pos) { return level.getTileEntity(pos) instanceof CableEntity c ? c : null; }

    @Override public TileEntity newBlockEntity(BlockPos pos, IBlockState state) { return new CableEntity(pos, state); }

    @Override protected VoxelShape getShape(IBlockState state, IBlockAccess level, BlockPos pos, CollisionContext context) {
        CableEntity c = at(level, pos);
        if (c == null) return Shapes.block();
        if (context instanceof EntityCollisionContext e && e.getEntity() instanceof EntityPlayer p) {
            CableEntity.Target t = c.target(p);
            if (t != null) return t.shape();
        }
        return c.shape();
    }
    @Override protected VoxelShape getCollisionShape(IBlockState state, IBlockAccess level, BlockPos pos, CollisionContext context) { CableEntity c = at(level, pos); return c == null ? Shapes.empty() : c.shape(); }
    @Override protected VoxelShape getOcclusionShape(IBlockState state, IBlockAccess level, BlockPos pos) { return Shapes.empty(); }
    /** Cuts what the cable carried when it is replaced by another block, while its block entity is still there. */
    @Override protected void onRemove(IBlockState state, World level, BlockPos pos, IBlockState now, boolean moved) {
        if (!moved && !States.is(state, now.getBlock()) && level.getTileEntity(pos) instanceof CableEntity c) c.preRemoveSideEffects(pos, state);
        super.onRemove(state, level, pos, now, moved);
    }
    @Override protected boolean propagatesSkylightDown(IBlockState state, IBlockAccess level, BlockPos pos) { return !state.getValue(SOLID); }
    @Override protected int getLightBlock(IBlockState state, IBlockAccess level, BlockPos pos) { return state.getValue(SOLID) ? 15 : 0; }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, IBlockState state, World level, BlockPos pos, EntityPlayer player, EnumHand hand, BlockHitResult hit) {
        CableEntity c = at(level, pos);
        if (c != null && c.framed()) {
            IBlockState look = CableWall.look(stack, level, pos, player, hand, hit);
            if (look != null && !States.hasBlockEntity(look) && player instanceof EntityPlayerMP p && CableWall.applyMaterial(p, c, stack, hand, hit)) {
                return ItemInteractionResult.SUCCESS;
            }
            // The same block again is meant for the place next to it.
            if (look == null || c.cover() != null && States.is(c.cover(), look.getBlock()) && (!States.hasBlockEntity(look) || Stacks.isSameItemSameComponents(c.coverStack(), stack))) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (player instanceof EntityPlayerMP p) return CableWall.disguise(p, c, stack, look) ? ItemInteractionResult.SUCCESS : ItemInteractionResult.FAIL;
            return ItemInteractionResult.SUCCESS;
        }
        CableEntity.Target t = c == null ? null : c.target(player);
        if (t == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (t.strand() != null && DyeUtils.isDye(stack)) return Crimper.dye(stack, c, t.strand(), player);
        if (t.part() == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (player instanceof EntityPlayerMP p) return t.part().use(p, stack, hit) ? ItemInteractionResult.SUCCESS : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        return t.part().wants(player, stack) ? ItemInteractionResult.SUCCESS : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override protected EnumActionResult useWithoutItem(IBlockState state, World level, BlockPos pos, EntityPlayer player, BlockHitResult hit) {
        CableEntity c = at(level, pos);
        CableEntity.Target t = c == null ? null : c.target(player);
        if (t == null || t.part() == null) return EnumActionResult.PASS;
        if (player instanceof EntityPlayerMP p) return t.part().use(p, ItemStack.EMPTY, hit) ? EnumActionResult.SUCCESS : EnumActionResult.PASS;
        return t.part().wants(player, ItemStack.EMPTY) ? EnumActionResult.SUCCESS : EnumActionResult.PASS;
    }

    @Override protected void attack(IBlockState state, World level, BlockPos pos, EntityPlayer player) {
        CableEntity c = at(level, pos);
        CableEntity.Target t = c == null ? null : c.target(player);
        if (t != null && t.part() != null && player instanceof EntityPlayerMP p) t.part().hit(p);
    }

    /** Forge calls this by its name in place of removing the block. Only the piece pointed at goes. Returns true if the block is gone. */
    public boolean onDestroyedByPlayer(IBlockState state, World level, BlockPos pos, EntityPlayer player, boolean willHarvest, FluidState fluid) {
        CableEntity c = at(level, pos);
        if (c == null) return level.setBlockState(pos, fluid.createLegacyBlock(), 11);
        if (!(level instanceof WorldServer server) || !(player instanceof EntityPlayerMP p)) return false;
        CableEntity.Target t = c.target(player);
        if (t == null) return false;
        breakPiece(server, c, t, p, false);
        return false;
    }

    /** Forge calls this by its name. Blocks with joined textures ask it what they stand beside, which is the cover if there is one. */
    public IBlockState getAppearance(IBlockState state, IBlockAccess level, BlockPos pos, EnumFacing side, @Nullable IBlockState queryState, @Nullable BlockPos queryPos) {
        CableEntity c = at(level, pos);
        return c == null || c.cover() == null ? state : c.cover();
    }

    /** Takes out one strand or part, after checking the player's right to do so. */
    public static boolean breakPiece(WorldServer level, CableEntity c, CableEntity.Target t, EntityPlayerMP player, boolean careful) {
        if (c.framed()) {
            if (Protection.protects() && !Protection.mayRewire(player, c)) { Laying.warn(player, "siliconics.refused.rewire"); return false; }
            c.uncover(!careful, !player.isCreative());
            return true;
        }
        Networks n = Networks.of(level.getMinecraftServer());
        long device = t.part() != null ? t.part().device().id() : t.strand() != null && n.run(t.strand().run()) != null ? n.run(t.strand().run()).plugs().getFirst().device() : 0;
        // A tool that lifts a part out with its settings is rewiring, whether or not blocks are protected.
        boolean guarded = (careful || Protection.protects()) && (t.part() == null || !t.part().removableBy(player));
        boolean refused = device != 0 ? !n.allows(player, device, Right.REWIRE) : t.part() == null && t.strand() == null && !Protection.mayRewire(player, c);
        if (guarded && refused) {
            Laying.warn(player, "siliconics.refused.rewire");
            level.notifyBlockUpdate(c.getPos(), Tiles.getBlockState(c), Tiles.getBlockState(c), 3);
            return false;
        }
        boolean drop = !player.isCreative();
        if (t.part() != null) c.remove(t.part(), careful, drop);
        else if (t.strand() != null) {
            n.cut(t.strand().run(), level, c.getPos(), drop);
            Sounds.play(level, c.getPos(), Sounds.UNPLUG);
        }
        else if (c.conduit()) { c.conduit(false); if (drop) States.popResource(level, c.getPos(), Stacks.of(Cables.CONDUIT.get())); }
        return true;
    }

    @Override protected void onExplosionHit(IBlockState state, World level, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> onHit) {
        CableEntity c = at(level, pos);
        if (c != null && c.conduit()) return;
        super.onExplosionHit(state, level, pos, explosion, onHit);
    }

    @Override protected void neighborChanged(IBlockState state, World level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        CableEntity c = at(level, pos);
        if (c != null && !level.isRemote) for (CablePart p : List.copyOf(c.parts())) p.neighbourChanged();
    }

    @Override protected boolean isSignalSource(IBlockState state) { return true; }
    /** {@code direction} points from the block that asks to this one. */
    @Override protected int getSignal(IBlockState state, IBlockAccess level, BlockPos pos, EnumFacing direction) {
        CableEntity c = at(level, pos);
        CablePart p = c == null ? null : c.part(Side.ALL[direction.getOpposite().ordinal()]);
        return p == null ? 0 : p.signal();
    }
    @Override protected int getDirectSignal(IBlockState state, IBlockAccess level, BlockPos pos, EnumFacing direction) { return getSignal(state, level, pos, direction); }

    @Override public ItemStack getCloneItemStack(World level, BlockPos pos, IBlockState state) {
        CableEntity c = at(level, pos);
        if (c == null) return ItemStack.EMPTY;
        if (c.framed()) return c.cover() == null ? CableEntity.coverItem.get() : c.coverStack();
        if (!c.strands().isEmpty()) return CableItem.stack(c.strands().getFirst().type(), c.strands().getFirst().colour(), 1);
        return c.parts().isEmpty() ? ItemStack.EMPTY : Stacks.of(c.parts().iterator().next().kind.item().get());
    }

    /** On this line water and lava wash away any block that is not solid, so they are kept out of it instead. */
    @Override public boolean canPlaceLiquid(@Nullable EntityPlayer player, IBlockAccess level, BlockPos pos, IBlockState state, Fluid fluid) { return false; }
    @Override public boolean placeLiquid(World level, BlockPos pos, IBlockState state, FluidState fluid) { return false; }
}
