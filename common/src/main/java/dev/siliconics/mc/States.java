package dev.siliconics.mc;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.minecraft.block.Block;
import net.minecraft.block.BlockChorusFlower;
import net.minecraft.block.BlockCocoa;
import net.minecraft.block.BlockCrops;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.BlockNetherWart;
import net.minecraft.block.BlockSnow;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.MapColor;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.oredict.OreDictionary;
import org.jspecify.annotations.Nullable;

/** What newer versions can ask of a block state. */
public final class States {
    private States() {}
    private static final String TAGGED = "block";

    public static boolean is(IBlockState s, Block block) { return s.getBlock() == block; }
    /** The state at a place with everything its block shows, which {@code getBlockState} alone does not give on this line. */
    public static IBlockState at(IBlockAccess level, BlockPos pos) { return level.getBlockState(pos).getActualState(level, pos); }
    /** Puts a block into a state, through its block entity where that keeps part of it. */
    public static void set(World level, BlockPos pos, IBlockState next, int flags) {
        if (next.getBlock() == level.getBlockState(pos).getBlock() && level.getTileEntity(pos) instanceof BaseBlockEntity e) e.become(next, flags);
        else level.setBlockState(pos, next, flags);
    }
    /** An ore is known by the ore dictionary, so {@code c:ores} and {@code c:ores/<name>} look at the damage value too. */
    public static boolean is(IBlockState s, TagKey<Block> tag) {
        if (!tag.location().getNamespace().equals("c")) return BuiltInRegistries.BLOCK.in(s.getBlock(), tag);
        return tag.location().getPath().equals("ores") ? !ores(s).isEmpty() : ores(s).contains(tag.location().getPath());
    }
    public static Stream<TagKey<Block>> getTags(IBlockState s) { return ores(s).stream().map(n -> TagKey.create(Registries.BLOCK, new ResourceLocation("c", n))); }
    private static final Map<IBlockState, Set<String>> ORES = new ConcurrentHashMap<>();
    /** {@code ores/iron} for {@code oreIron}. */
    private static Set<String> ores(IBlockState s) {
        return ORES.computeIfAbsent(s, k -> {
            Item item = Item.getItemFromBlock(s.getBlock());
            if (item == Items.AIR) return Set.of();
            Set<String> out = new TreeSet<>();
            for (int id : OreDictionary.getOreIDs(new ItemStack(item, 1, s.getBlock().getMetaFromState(s)))) {
                String name = OreDictionary.getOreName(id);
                if (name.startsWith("ore") && name.length() > 3 && Character.isUpperCase(name.charAt(3))) out.add("ores/" + name.substring(3).toLowerCase(Locale.ROOT));
            }
            return out;
        });
    }
    public static boolean isAir(IBlockState s) { return s.getMaterial() == Material.AIR; }
    public static boolean hasProperty(IBlockState s, IProperty<?> p) { return s.getPropertyKeys().contains(p); }
    public static boolean canBeReplaced(IBlockState s) { return s.getMaterial().isReplaceable(); }
    /** For a state at any place, which need not be the clicked one. */
    public static boolean canBeReplaced(IBlockState s, BlockPlaceContext c) { return canBeReplaced(s) && (s.getBlock() != Blocks.SNOW_LAYER || s.getValue(BlockSnow.LAYERS) == 1); }
    public static boolean canOcclude(IBlockState s) { return s.isOpaqueCube(); }
    public static boolean liquid(IBlockState s) { return s.getMaterial().isLiquid(); }
    public static FluidState getFluidState(IBlockState s) { return FluidState.of(s); }
    public static float getDestroySpeed(IBlockState s, IBlockAccess level, BlockPos pos) { return level instanceof World w ? s.getBlockHardness(w, pos) : 1; }
    public static int getLightEmission(IBlockState s) { return s.getLightValue(); }
    public static MapColor getMapColor(IBlockState s, IBlockAccess level, BlockPos pos) { return s.getMapColor(level, pos); }
    public static MapColor mapColor(int id) { MapColor c = id < 0 || id >= MapColor.COLORS.length ? null : MapColor.COLORS[id]; return c == null ? MapColor.AIR : c; }
    public static RenderShape getRenderShape(IBlockState s) {
        return switch (s.getRenderType()) { case MODEL -> RenderShape.MODEL; case ENTITYBLOCK_ANIMATED -> RenderShape.ENTITYBLOCK_ANIMATED; default -> RenderShape.INVISIBLE; };
    }
    public static long getSeed(IBlockState s, BlockPos pos) { return MathHelper.getPositionRandom(pos); }
    public static SoundType getSoundType(IBlockState s) { return s.getBlock().getSoundType(); }
    public static boolean hasAnalogOutputSignal(IBlockState s) { return s.hasComparatorInputOverride(); }
    public static int getAnalogOutputSignal(IBlockState s, World level, BlockPos pos) { return s.getComparatorInputOverride(level, pos); }
    public static boolean hasBlockEntity(IBlockState s) { return s.getBlock().hasTileEntity(s); }
    public static boolean isFaceSturdy(IBlockState s, IBlockAccess level, BlockPos pos, EnumFacing side) { return s.getBlockFaceShape(level, pos, side) == BlockFaceShape.SOLID; }
    /** A grown plant has nothing left to do, although 1.12.2 goes on giving it turns. */
    public static boolean isRandomlyTicking(IBlockState s) {
        return s.getBlock().getTickRandomly() && !(s.getBlock() instanceof BlockCrops crops ? crops.isMaxAge(s) : s.getBlock() instanceof BlockNetherWart ? s.getValue(BlockNetherWart.AGE) == 3
                : s.getBlock() instanceof BlockCocoa ? s.getValue(BlockCocoa.AGE) == 2 : s.getBlock() instanceof BlockChorusFlower && s.getValue(BlockChorusFlower.AGE) == 5);
    }
    public static void randomTick(IBlockState s, WorldServer level, BlockPos pos, Random random) { s.getBlock().randomTick(level, pos, s, random); }
    public static boolean requiresCorrectToolForDrops(IBlockState s) { return !s.getMaterial().isToolNotRequired(); }
    public static IBlockState rotate(IBlockState s, Rotation by) { return s.withRotation(by); }
    public static int getSignal(IBlockState s, IBlockAccess level, BlockPos pos, EnumFacing side) { return s.getWeakPower(level, pos, side); }

    public static VoxelShape getShape(IBlockState s, IBlockAccess level, BlockPos pos) {
        if (s.getBlock() instanceof BaseBlock own) return own.getShape(s, level, pos, CollisionContext.empty());
        AxisAlignedBB b = isAir(s) ? null : s.getBoundingBox(level, pos);
        return b == null ? Shapes.empty() : Shapes.create(b);
    }
    public static VoxelShape getCollisionShape(IBlockState s, IBlockAccess level, BlockPos pos) {
        if (s.getBlock() instanceof BaseBlock own) return own.getCollisionShape(s, level, pos, CollisionContext.empty());
        AxisAlignedBB b = s.getCollisionBoundingBox(level, pos);
        return b == null ? Shapes.empty() : Shapes.create(b);
    }
    public static VoxelShape box(double x, double y, double z, double toX, double toY, double toZ) { return Shapes.create(x / 16, y / 16, z / 16, toX / 16, toY / 16, toZ / 16); }
    public static boolean isShapeFullBlock(VoxelShape s) { for (AxisAlignedBB b : s.boxes) if (b.minX <= 0 && b.minY <= 0 && b.minZ <= 0 && b.maxX >= 1 && b.maxY >= 1 && b.maxZ >= 1) return true; return false; }
    static boolean fullSide(VoxelShape s, EnumFacing side) {
        for (AxisAlignedBB b : s.boxes) {
            boolean x = b.minX <= 0 && b.maxX >= 1, y = b.minY <= 0 && b.maxY >= 1, z = b.minZ <= 0 && b.maxZ >= 1;
            if (switch (side) { case DOWN -> b.minY <= 0 && x && z; case UP -> b.maxY >= 1 && x && z; case NORTH -> b.minZ <= 0 && x && y; case SOUTH -> b.maxZ >= 1 && x && y; case WEST -> b.minX <= 0 && y && z; case EAST -> b.maxX >= 1 && y && z; }) return true;
        }
        return false;
    }

    /** The state a block would take there, or null if it would not stand. */
    public static @Nullable IBlockState placed(Block block, BlockPlaceContext c, ItemStack stack) {
        if (block instanceof BaseBlock own) return own.getStateForPlacement(c);
        Vec3d in = c.getClickLocation().subtract(new Vec3d(c.getClickedPos()));
        return block.getStateForPlacement(c.getLevel(), c.getClickedPos(), c.getClickedFace(), (float) in.x, (float) in.y, (float) in.z, stack.getItem().getMetadata(stack.getMetadata()), c.getPlayer(), c.getHand());
    }

    public static Item asItem(Block block) {
        Item own = Item.getItemFromBlock(block);
        // The game knows only items that place a block in the plain way. A door is placed by an item of another kind.
        return own != Items.AIR || !(block instanceof BaseBlock || block instanceof BlockDoor) ? own : BuiltInRegistries.ITEM.get(block.getRegistryName());
    }
    /** The item that stands for a block, which for a crop or for sugar cane is what one plants. */
    public static ItemStack item(IBlockState s, World level, BlockPos pos) {
        ItemStack plain = new ItemStack(s.getBlock(), 1, s.getBlock().damageDropped(s));
        return plain.isEmpty() ? s.getBlock().getItem(level, pos, s) : plain;
    }
    public static Component getName(Block block) { return Component.translatable(block.getTranslationKey().startsWith("block.") ? block.getTranslationKey() : block.getTranslationKey() + ".name"); }
    public static void popResource(World level, BlockPos pos, ItemStack stack) { Block.spawnAsEntity(level, pos, stack); }
    /** What breaking this with that tool would give. */
    public static List<ItemStack> getDrops(IBlockState s, WorldServer level, BlockPos pos, @Nullable TileEntity entity, @Nullable Entity by, ItemStack tool) {
        if (s.getBlock() instanceof BaseBlock own) return own.drops(s, level, pos, entity, by, tool);
        if (net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(net.minecraft.init.Enchantments.SILK_TOUCH, tool) > 0 && by instanceof EntityPlayer p && s.getBlock().canSilkHarvest(level, pos, s, p))
            return List.of(s.getBlock().getPickBlock(s, new RayTraceResult(new Vec3d(pos), EnumFacing.UP, pos), level, pos, p));
        NonNullList<ItemStack> out = NonNullList.create();
        s.getBlock().getDrops(out, level, pos, s, net.minecraft.enchantment.EnchantmentHelper.getEnchantmentLevel(net.minecraft.init.Enchantments.FORTUNE, tool));
        return out;
    }

    private static <T extends Comparable<T>> String name(IBlockState s, IProperty<T> p) { return p.getName(s.getValue(p)); }
    static Map<String, String> written(IBlockState s) {
        Map<String, String> out = new TreeMap<>();
        for (IProperty<?> p : s.getPropertyKeys()) if (!s.getValue(p).equals(s.getBlock().getDefaultState().getValue(p))) out.put(p.getName(), name(s, p));
        return out;
    }
    private static <T extends Comparable<T>> IBlockState with(IBlockState s, IProperty<T> p, String value) { T v = p.parseValue(value).orNull(); return v == null ? s : s.withProperty(p, v); }
    static IBlockState read(Block block, Map<String, String> properties) {
        IBlockState s = block.getDefaultState();
        for (IProperty<?> p : s.getPropertyKeys()) if (properties.containsKey(p.getName())) s = with(s, p, properties.get(p.getName()));
        return s;
    }
    /** The name of a kind of block, with its number where one block stands for several kinds: {@code minecraft:stone:1}. */
    public static ResourceLocation id(IBlockState s) {
        ResourceLocation block = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        int kind = s.getBlock().damageDropped(s);
        return kind == 0 || s.getBlock() instanceof BaseBlock ? block : new ResourceLocation(block.getNamespace(), block.getPath() + ":" + s.getBlock().getMetaFromState(s));
    }
    /** The usual state of that kind, or null when its mod is gone. */
    public static @Nullable IBlockState byId(ResourceLocation id) { return Flat.find(id.toString()); }
    /** What the kind is called. A block that stands for several kinds has a name for each in its item. */
    public static Component getName(IBlockState s) {
        ItemStack stack = new ItemStack(s.getBlock(), 1, s.getBlock().damageDropped(s));
        return stack.isEmpty() ? getName(s.getBlock()) : Component.translatable(stack.getTranslationKey() + (s.getBlock() instanceof BaseBlock ? "" : ".name"));
    }
}
