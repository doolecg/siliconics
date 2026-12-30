package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.block.Block;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.Mirror;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Explosion;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraftforge.common.property.ExtendedBlockState;
import net.minecraftforge.common.property.IExtendedBlockState;
import net.minecraftforge.common.property.IUnlistedProperty;
import org.jspecify.annotations.Nullable;

/**
 * Base of the mod's blocks. It turns the calls of 1.12.2 into those of newer versions, which the blocks override. All states must fit
 * in the sixteen that 1.12.2 can save, but for what {@link #shown} names. Their numbers follow from the names and values of the properties, so adding a property to a
 * block that is already in worlds changes what is saved there.
 */
public class BaseBlock extends Block {
    /** Solid like iron, but any tool, or none, gets the block back. */
    private static final Material CASING = new Material(MapColor.IRON);
    protected final BlockProperties properties;
    protected final StateDefinition stateDefinition;
    private IBlockState @Nullable [] byMeta;

    public BaseBlock(BlockProperties properties) {
        super(CASING);
        this.properties = properties;
        stateDefinition = new StateDefinition(blockState);
        setHardness(properties.hardness);
        // The game multiplies what is set here by three and divides by five when it asks.
        setResistance(properties.resistance * 5 / 3);
        setSoundType(properties.sound);
        fullBlock = properties.occludes;
        lightOpacity = properties.occludes ? 255 : 0;
        translucent = !properties.occludes;
        if (byMeta().length > 16) throw new IllegalStateException(getClass() + " has more states than can be saved");
    }

    // ------------------------------------------------------------------ states
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, IBlockState> builder) {}
    @Override protected final BlockStateContainer createBlockState() {
        StateDefinition.Builder<Block, IBlockState> b = new StateDefinition.Builder<>();
        createBlockStateDefinition(b);
        return new ExtendedBlockState(this, b.properties.toArray(new IProperty<?>[0]), new IUnlistedProperty<?>[] {LOOK});
    }
    /** What the model of a block has to know about its place, such as the blocks beside it. */
    public static final IUnlistedProperty<Object> LOOK = new IUnlistedProperty<>() {
        @Override public String getName() { return "look"; }
        @Override public boolean isValid(Object value) { return true; }
        @Override public Class<Object> getType() { return Object.class; }
        @Override public String valueToString(Object value) { return value.toString(); }
    };
    /** The models of the mod, which only a client has. */
    public interface Models {
        boolean draws(IBlockState state, BlockRenderLayer layer);
        @Nullable Object look(IBlockState state, IBlockAccess level, BlockPos pos);
    }
    /** Set by the loader on a client. */
    public static @Nullable Models models;
    // The game asks before it asks for what a block shows, so a block with such a state goes through every layer and its model sorts it out.
    @Override public final boolean canRenderInLayer(IBlockState state, BlockRenderLayer layer) { return models == null ? super.canRenderInLayer(state, layer) : !shown().isEmpty() || models.draws(state, layer); }
    @Override public final IBlockState getExtendedState(IBlockState state, IBlockAccess level, BlockPos pos) {
        Object look = models == null ? null : models.look(state, level, pos);
        return look == null ? state : ((IExtendedBlockState) state).withProperty(LOOK, look);
    }
    protected final void registerDefaultState(IBlockState state) { setDefaultState(state); }
    /**
     * What does not fit in the number that 1.12.2 saves for a block. Its block entity keeps these, see {@link BaseBlockEntity#become}. The
     * world itself gives the first value of each, so ask the block entity for the state, or {@link #getActualState}.
     */
    protected Set<IProperty<?>> shown() { return Set.of(); }
    /** Where the block entity is that keeps them. */
    protected BlockPos keeper(IBlockState state, BlockPos pos) { return pos; }
    /** A state as the world saves it. */
    final IBlockState saved(IBlockState state) {
        for (IProperty<?> p : shown()) state = first(state, p);
        return state;
    }
    private static <T extends Comparable<T>> IBlockState first(IBlockState s, IProperty<T> p) { return s.withProperty(p, p.getAllowedValues().iterator().next()); }
    /** A state with what another one shows. */
    final IBlockState showing(IBlockState state, IBlockState like) {
        for (IProperty<?> p : shown()) state = as(state, p, like);
        return state;
    }
    private static <T extends Comparable<T>> IBlockState as(IBlockState s, IProperty<T> p, IBlockState like) { return s.withProperty(p, like.getValue(p)); }
    @Override public final IBlockState getActualState(IBlockState state, IBlockAccess level, BlockPos pos) {
        if (shown().isEmpty()) return state;
        // A chunk keeps the very state that was put into it until it is saved, so what is not saved is taken out again here.
        return level.getTileEntity(keeper(state, pos)) instanceof BaseBlockEntity e && e.look() instanceof IBlockState look && look.getBlock() == this ? showing(state, look) : saved(state);
    }

    private IBlockState[] byMeta() { return byMeta != null ? byMeta : (byMeta = blockState.getValidStates().stream().filter(s -> saved(s) == s).toArray(IBlockState[]::new)); }
    @Override public int getMetaFromState(IBlockState state) {
        IBlockState[] all = byMeta();
        IBlockState saved = saved(state);
        for (int i = 0; i < all.length; i++) if (all[i] == saved) return i;
        return 0;
    }
    @Override public IBlockState getStateFromMeta(int meta) { return meta < byMeta().length ? byMeta()[meta] : getDefaultState(); }
    protected IBlockState rotate(IBlockState state, Rotation by) { return state; }
    protected IBlockState mirror(IBlockState state, Mirror by) { return state; }
    @Override public final IBlockState withRotation(IBlockState state, Rotation by) { return rotate(state, by); }
    @Override public final IBlockState withMirror(IBlockState state, Mirror by) { return mirror(state, by); }

    // ------------------------------------------------------------------ shapes and light
    protected VoxelShape getShape(IBlockState state, IBlockAccess level, BlockPos pos, CollisionContext context) { return Shapes.block(); }
    protected VoxelShape getCollisionShape(IBlockState state, IBlockAccess level, BlockPos pos, CollisionContext context) { return getShape(state, level, pos, context); }
    protected VoxelShape getOcclusionShape(IBlockState state, IBlockAccess level, BlockPos pos) { return getShape(state, level, pos, CollisionContext.empty()); }
    protected int getLightBlock(IBlockState state, IBlockAccess level, BlockPos pos) { return properties.occludes ? 15 : 0; }
    protected boolean propagatesSkylightDown(IBlockState state, IBlockAccess level, BlockPos pos) { return !properties.occludes; }
    protected float getShadeBrightness(IBlockState state, IBlockAccess level, BlockPos pos) { return properties.occludes ? 0.2f : 1; }
    protected boolean skipRendering(IBlockState state, IBlockState beside, EnumFacing side) { return false; }

    /** What a player who looks at the block sees outlined, which can be a single part of it. */
    public final VoxelShape outlineFor(IBlockState state, World level, BlockPos pos, EntityPlayer player) { return getShape(state, level, pos, CollisionContext.of(player)); }
    @Override public final AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess level, BlockPos pos) { return getShape(state, level, pos, CollisionContext.empty()).bounds(); }
    @Override public final void addCollisionBoxToList(IBlockState state, World level, BlockPos pos, AxisAlignedBB near, List<AxisAlignedBB> out, @Nullable Entity entity, boolean actual) {
        for (AxisAlignedBB b : getCollisionShape(state, level, pos, entity == null ? CollisionContext.empty() : CollisionContext.of(entity)).boxes) {
            AxisAlignedBB at = b.offset(pos);
            if (near.intersects(at)) out.add(at);
        }
    }
    @Override public final @Nullable AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess level, BlockPos pos) {
        VoxelShape s = getCollisionShape(state, level, pos, CollisionContext.empty());
        return s.isEmpty() ? NULL_AABB : s.bounds();
    }
    @Override public @Nullable RayTraceResult collisionRayTrace(IBlockState state, World level, BlockPos pos, Vec3d from, Vec3d to) {
        BlockHitResult hit = getShape(state, level, pos, CollisionContext.empty()).clip(from, to, pos);
        return hit == null ? null : new RayTraceResult(hit.getLocation(), hit.getDirection(), pos);
    }
    @Override public boolean isOpaqueCube(IBlockState state) { return properties != null && properties.occludes; }
    @Override public boolean isFullCube(IBlockState state) { return properties != null && properties.occludes; }
    @Override public boolean isNormalCube(IBlockState state, IBlockAccess level, BlockPos pos) { return properties.conducts != null ? properties.conducts.test(state, level, pos) : properties.occludes; }
    @Override public boolean causesSuffocation(IBlockState state) { return properties.suffocates == null ? properties.occludes : properties.suffocates.test(state, new Alone(state), BlockPos.ORIGIN); }
    @Override public int getLightOpacity(IBlockState state, IBlockAccess level, BlockPos pos) {
        int blocks = getLightBlock(state, level, pos);
        return blocks >= 15 ? 255 : Math.max(blocks, propagatesSkylightDown(state, level, pos) ? 0 : 1);
    }
    @Override public int getLightValue(IBlockState state, IBlockAccess level, BlockPos pos) { return properties.light.applyAsInt(state); }
    @Override public float getAmbientOcclusionLightValue(IBlockState state) { return getShadeBrightness(state, new Alone(state), BlockPos.ORIGIN); }
    @Override public boolean canCreatureSpawn(IBlockState state, IBlockAccess level, BlockPos pos, EntityLiving.SpawnPlacementType type) {
        return properties.spawns == null ? super.canCreatureSpawn(state, level, pos, type) : properties.spawns.test(state, level, pos, null);
    }
    @Override public BlockFaceShape getBlockFaceShape(IBlockAccess level, IBlockState state, BlockPos pos, EnumFacing side) {
        return States.isShapeFullBlock(getOcclusionShape(state, level, pos)) || States.fullSide(getShape(state, level, pos, CollisionContext.empty()), side) ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
    }
    @Override public boolean shouldSideBeRendered(IBlockState state, IBlockAccess level, BlockPos pos, EnumFacing side) {
        return !skipRendering(state, level.getBlockState(pos.offset(side)), side) && super.shouldSideBeRendered(state, level, pos, side);
    }
    /** Where a state is asked about without a place. */
    private record Alone(IBlockState state) implements IBlockAccess {
        @Override public @Nullable TileEntity getTileEntity(BlockPos pos) { return null; }
        @Override public int getCombinedLight(BlockPos pos, int light) { return 0; }
        @Override public IBlockState getBlockState(BlockPos pos) { return pos.equals(BlockPos.ORIGIN) ? state : Blocks.AIR.getDefaultState(); }
        @Override public boolean isAirBlock(BlockPos pos) { return !pos.equals(BlockPos.ORIGIN); }
        @Override public Biome getBiome(BlockPos pos) { return net.minecraft.init.Biomes.PLAINS; }
        @Override public int getStrongPower(BlockPos pos, EnumFacing side) { return 0; }
        @Override public WorldType getWorldType() { return WorldType.DEFAULT; }
        @Override public boolean isSideSolid(BlockPos pos, EnumFacing side, boolean or) { return or; }
    }

    // ------------------------------------------------------------------ coming and going
    public @Nullable IBlockState getStateForPlacement(BlockPlaceContext context) { return getDefaultState(); }
    @Override public final IBlockState getStateForPlacement(World level, BlockPos pos, EnumFacing face, float x, float y, float z, int meta, EntityLivingBase by, EnumHand hand) {
        IBlockState s = getStateForPlacement(BlockPlaceContext.at(level, by instanceof EntityPlayer p ? p : null, hand, by.getHeldItem(hand), pos, face, new Vec3d(pos.getX() + x, pos.getY() + y, pos.getZ() + z)));
        return s == null ? getDefaultState() : s;
    }
    protected void onPlace(IBlockState state, World level, BlockPos pos, IBlockState was, boolean moved) {}
    @Override public final void onBlockAdded(World level, BlockPos pos, IBlockState state) { onPlace(state, level, pos, Blocks.AIR.getDefaultState(), false); }
    protected void onRemove(IBlockState state, World level, BlockPos pos, IBlockState now, boolean moved) {}
    @Override public final void breakBlock(World level, BlockPos pos, IBlockState state) {
        onRemove(state, level, pos, level.getBlockState(pos), false);
        super.breakBlock(level, pos, state);
    }
    public void setPlacedBy(World level, BlockPos pos, IBlockState state, @Nullable EntityLivingBase by, ItemStack stack) {}
    @Override public final void onBlockPlacedBy(World level, BlockPos pos, IBlockState state, EntityLivingBase by, ItemStack stack) {
        if (level.getTileEntity(pos) instanceof BaseBlockEntity e) e.applyComponentsFromItemStack(stack);
        setPlacedBy(level, pos, state, by, stack);
    }
    public IBlockState playerWillDestroy(World level, BlockPos pos, IBlockState state, EntityPlayer player) { return state; }
    @Override public final void onBlockHarvested(World level, BlockPos pos, IBlockState state, EntityPlayer player) { playerWillDestroy(level, pos, state, player); }
    public boolean onDestroyedByPlayer(IBlockState state, World level, BlockPos pos, EntityPlayer player, boolean willHarvest, FluidState fluid) { return level.setBlockState(pos, fluid.createLegacyBlock(), level.isRemote ? 11 : 3); }
    @Override public final boolean removedByPlayer(IBlockState state, World level, BlockPos pos, EntityPlayer player, boolean willHarvest) {
        onBlockHarvested(level, pos, state, player);
        return onDestroyedByPlayer(state, level, pos, player, willHarvest, Fluids.EMPTY.defaultFluidState());
    }
    protected void onExplosionHit(IBlockState state, World level, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> drops) { super.onBlockExploded(level, pos, explosion); }
    @Override public final void onBlockExploded(World level, BlockPos pos, Explosion explosion) { onExplosionHit(level.getBlockState(pos), level, pos, explosion, (stack, at) -> States.popResource(level, at, stack)); }

    // ------------------------------------------------------------------ drops
    /** What breaking this gives. A block entity adds what it hands to its item. */
    protected List<ItemStack> drops(IBlockState state, WorldServer level, BlockPos pos, @Nullable TileEntity entity, @Nullable Entity by, ItemStack tool) {
        if (!properties.drops) return List.of();
        // The lower half of a tall block stands for all of it.
        for (IProperty<?> p : state.getPropertyKeys()) if (state.getValue(p) == DoubleBlockHalf.UPPER) return List.of();
        ItemStack own = getCloneItemStack(level, pos, state);
        if (own.isEmpty()) return List.of();
        if (entity instanceof BaseBlockEntity e) e.collectImplicitComponents(new DataComponentMap.Builder(own));
        return List.of(own);
    }
    @Override public final void getDrops(NonNullList<ItemStack> out, IBlockAccess level, BlockPos pos, IBlockState state, int fortune) {
        if (level instanceof WorldServer server) out.addAll(drops(state, server, pos, level.getTileEntity(pos), null, ItemStack.EMPTY));
    }
    /** The block entity is already gone from the world here, but the game kept it for this. */
    @Override public final void harvestBlock(World level, EntityPlayer player, BlockPos pos, IBlockState state, @Nullable TileEntity entity, ItemStack tool) {
        player.addStat(net.minecraft.stats.StatList.getBlockStats(this));
        player.addExhaustion(0.005f);
        if (!(level instanceof WorldServer server)) return;
        List<ItemStack> all = new ArrayList<>(drops(state, server, pos, entity, player, tool));
        float chance = net.minecraftforge.event.ForgeEventFactory.fireBlockHarvesting(all, level, pos, state, 0, 1, false, player);
        for (ItemStack s : all) if (level.rand.nextFloat() <= chance) States.popResource(level, pos, s);
    }
    protected ItemStack getCloneItemStack(World level, BlockPos pos, IBlockState state) { return new ItemStack(this); }
    @Override public final ItemStack getPickBlock(IBlockState state, RayTraceResult hit, World level, BlockPos pos, EntityPlayer player) { return getCloneItemStack(level, pos, state); }

    // ------------------------------------------------------------------ use
    protected ItemInteractionResult useItemOn(ItemStack stack, IBlockState state, World level, BlockPos pos, EntityPlayer player, EnumHand hand, BlockHitResult hit) { return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION; }
    protected EnumActionResult useWithoutItem(IBlockState state, World level, BlockPos pos, EntityPlayer player, BlockHitResult hit) { return EnumActionResult.PASS; }
    @Override public final boolean onBlockActivated(World level, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float x, float y, float z) {
        BlockHitResult hit = new BlockHitResult(new Vec3d(pos.getX() + x, pos.getY() + y, pos.getZ() + z), side, pos, false);
        return switch (useItemOn(player.getHeldItem(hand), state, level, pos, player, hand, hit)) {
            case SUCCESS, CONSUME, FAIL -> true;
            case SKIP_DEFAULT_BLOCK_INTERACTION -> false;
            case PASS_TO_DEFAULT_BLOCK_INTERACTION -> hand == EnumHand.MAIN_HAND && useWithoutItem(state, level, pos, player, hit) != EnumActionResult.PASS;
        };
    }
    protected void attack(IBlockState state, World level, BlockPos pos, EntityPlayer player) {}
    @Override public final void onBlockClicked(World level, BlockPos pos, EntityPlayer player) { attack(level.getBlockState(pos), level, pos, player); }

    // ------------------------------------------------------------------ neighbours, ticks and redstone
    protected void neighborChanged(IBlockState state, World level, BlockPos pos, Block block, BlockPos from, boolean moved) {}
    /** What this becomes when the block on that side changed. Air breaks it. */
    protected IBlockState updateShape(IBlockState state, EnumFacing side, IBlockState beside, World level, BlockPos pos, BlockPos from) { return state; }
    @Override public final void neighborChanged(IBlockState state, World level, BlockPos pos, Block block, BlockPos from) {
        for (EnumFacing side : EnumFacing.values()) {
            if (!pos.offset(side).equals(from)) continue;
            IBlockState now = updateShape(state, side, level.getBlockState(from), level, pos, from);
            if (now == state) break;
            if (now.getBlock() == Blocks.AIR) level.destroyBlock(pos, true);
            else level.setBlockState(pos, now, 3);
            return;
        }
        neighborChanged(state, level, pos, block, from, false);
    }
    protected void tick(IBlockState state, WorldServer level, BlockPos pos, RandomSource random) {}
    @Override public final void updateTick(World level, BlockPos pos, IBlockState state, Random random) { if (level instanceof WorldServer server) tick(state, server, pos, new RandomSource(random)); }
    protected boolean isSignalSource(IBlockState state) { return false; }
    protected int getSignal(IBlockState state, IBlockAccess level, BlockPos pos, EnumFacing side) { return 0; }
    protected int getDirectSignal(IBlockState state, IBlockAccess level, BlockPos pos, EnumFacing side) { return 0; }
    protected boolean hasAnalogOutputSignal(IBlockState state) { return false; }
    protected int getAnalogOutputSignal(IBlockState state, World level, BlockPos pos) { return 0; }
    @Override public final boolean canProvidePower(IBlockState state) { return isSignalSource(state); }
    @Override public final int getWeakPower(IBlockState state, IBlockAccess level, BlockPos pos, EnumFacing side) { return getSignal(state, level, pos, side); }
    @Override public final int getStrongPower(IBlockState state, IBlockAccess level, BlockPos pos, EnumFacing side) { return getDirectSignal(state, level, pos, side); }
    @Override public final boolean hasComparatorInputOverride(IBlockState state) { return hasAnalogOutputSignal(state); }
    @Override public final int getComparatorInputOverride(IBlockState state, World level, BlockPos pos) { return getAnalogOutputSignal(state, level, pos); }

    // ------------------------------------------------------------------ block entities and names
    @Override public final boolean hasTileEntity(IBlockState state) { return this instanceof EntityBlock; }
    @Override public final @Nullable TileEntity createTileEntity(World level, IBlockState state) { return this instanceof EntityBlock e ? e.newBlockEntity(BlockPos.ORIGIN, state) : null; }
    @Override public String getTranslationKey() { ResourceLocation id = getRegistryName(); return id == null ? super.getTranslationKey() : "block." + id.getNamespace() + "." + id.getPath(); }
    @Override public String getLocalizedName() { return Component.translatable(getTranslationKey()).getString(); }
}
