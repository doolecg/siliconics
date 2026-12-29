package dev.siliconics.mc;

import dev.siliconics.platform.Platform;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.world.NextTickListEntry;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.RegionFileCache;
import net.minecraft.world.gen.structure.MapGenStructureData;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraftforge.common.util.Constants;
import org.jspecify.annotations.Nullable;

/** What newer versions can do with a world or a chunk. */
public final class Levels {
    private Levels() {}

    public static final ResourceKey<World> OVERWORLD = key("minecraft:overworld"), NETHER = key("minecraft:the_nether"), END = key("minecraft:the_end");
    private static ResourceKey<World> key(String id) { return ResourceKey.create(Registries.DIMENSION, new ResourceLocation(id)); }
    private static final Map<Integer, ResourceKey<World>> NAMES = new ConcurrentHashMap<>(Map.of(0, OVERWORLD, -1, NETHER, 1, END));
    private static final Map<ResourceKey<World>, Integer> NUMBERS = new ConcurrentHashMap<>(Map.of(OVERWORLD, 0, NETHER, -1, END, 1));
    /** Gives a world of the mod its name. Those of other mods are named by their number. */
    public static void name(int number, ResourceKey<World> key) { NAMES.put(number, key); NUMBERS.put(key, number); }
    public static ResourceKey<World> dimension(int number) { return NAMES.computeIfAbsent(number, n -> key("dimension:" + n)); }
    public static ResourceKey<World> dimension(World level) { return dimension(level.provider.getDimension()); }
    /** The number of a world, or null for a name that belongs to none. */
    public static @Nullable Integer number(ResourceKey<World> key) {
        Integer known = NUMBERS.get(key);
        if (known != null || !key.location().getNamespace().equals("dimension")) return known;
        try {
            return Integer.valueOf(key.location().getPath());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static RegistryAccess registryAccess(World level) { return RegistryAccess.GAME; }
    public static RecipeManager getRecipeManager(World level) { return RecipeManager.INSTANCE; }
    /** Marks the chunk for saving and nothing else. */
    public static void blockEntityChanged(World level, BlockPos pos) { if (level.isBlockLoaded(pos)) level.getChunk(pos).markDirty(); }
    public static FluidState getFluidState(World level, BlockPos pos) { return FluidState.of(level.getBlockState(pos)); }
    public static boolean isInWorldBounds(World level, BlockPos pos) { return level.isValid(pos); }
    public static int getMaxBuildHeight(World level) { return level.getHeight(); }
    public static void playSound(World level, @Nullable EntityPlayer not, BlockPos at, SoundEvent sound, SoundCategory category, float volume, float pitch) { level.playSound(not, at, sound, category, volume, pitch); }
    public static boolean removeBlock(World level, BlockPos pos, boolean moved) { return level.setBlockState(pos, Blocks.AIR.getDefaultState(), 3); }
    public static void setBlockEntity(World level, TileEntity entity) { level.setTileEntity(entity.getPos(), entity); }
    public static void updateNeighbourForOutputSignal(World level, BlockPos pos, Block block) { level.updateComparatorOutputLevel(pos, block); }
    public static void updateNeighborsAt(World level, BlockPos pos, Block block) { level.notifyNeighborsOfStateChange(pos, block, false); }
    public static void scheduleTick(World level, BlockPos pos, Block block, int in) { level.scheduleUpdate(pos, block, in); }
    public static boolean destroyBlock(World level, BlockPos pos, boolean drop) { return level.destroyBlock(pos, drop); }
    public static boolean destroyBlock(World level, BlockPos pos, boolean drop, @Nullable Entity by) { return level.destroyBlock(pos, drop); }

    public static List<Entity> getEntities(World level, @Nullable Entity not, AxisAlignedBB in, Predicate<? super Entity> that) { return level.getEntitiesInAABBexcluding(not, in, that::test); }
    public static <E extends Entity> List<E> getEntitiesOfClass(World level, Class<E> kind, AxisAlignedBB in) { return level.getEntitiesWithinAABB(kind, in); }
    public static <E extends Entity> List<E> getEntitiesOfClass(World level, Class<E> kind, AxisAlignedBB in, Predicate<? super E> that) { return level.getEntitiesWithinAABB(kind, in, that::test); }
    public static boolean noCollision(World level, AxisAlignedBB box) { return noCollision(level, null, box); }
    public static boolean noCollision(World level, @Nullable Entity not, AxisAlignedBB box) { return level.getCollisionBoxes(not, box).isEmpty(); }
    /** Whether no creature stands where this block would go. */
    public static boolean isUnobstructed(World level, IBlockState state, BlockPos pos, CollisionContext context) {
        AxisAlignedBB box = state.getCollisionBoundingBox(level, pos);
        return box == null || level.checkNoEntityCollision(box.offset(pos), null);
    }

    public static DimensionDataStorage getDataStorage(WorldServer level) { return DimensionDataStorage.of(level); }
    public static boolean isPositionEntityTicking(WorldServer level, BlockPos pos) { return level.isBlockLoaded(pos) && level.isChunkGeneratedAt(pos.getX() >> 4, pos.getZ() >> 4); }
    /** Opens the chunks round a place, a few at each call. */
    public static void fetch(WorldServer level, BlockPos at, int reach) {
        int left = 4;
        List<ChunkPos> near = new ArrayList<>();
        for (int x = at.getX() - reach >> 4; x <= at.getX() + reach >> 4; x++) for (int z = at.getZ() - reach >> 4; z <= at.getZ() + reach >> 4; z++) {
            if (getChunkNow(level, x, z) == null && left-- <= 0) continue;
            near.add(new ChunkPos(x, z));
        }
        // The game lets go at once of all land of a dimension that nobody is in, so it has to be held.
        Platform.GET.visit(level, at, near);
        for (ChunkPos c : near) level.getChunk(c.x, c.z);
    }
    /** A look that does not keep the chunk loaded, which one by the usual way does. */
    public static @Nullable Chunk getChunkNow(WorldServer level, int x, int z) { return level.getChunkProvider().loadedChunks.get(ChunkPos.asLong(x, z)); }
    /** The world time at which the chunk on disk was last written, or the least number there is when it never was. */
    public static long savedAt(WorldServer level, ChunkPos chunk) {
        try (var in = RegionFileCache.getChunkInputStream(level.getChunkSaveLocation(), chunk.x, chunk.z)) {
            return in == null ? Long.MIN_VALUE : CompressedStreamTools.read(in).getCompoundTag("Level").getLong("LastUpdate");
        } catch (IOException e) {
            return Long.MIN_VALUE;
        }
    }

    public static int sendParticles(WorldServer level, ParticleOptions what, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        level.spawnParticle(what.vanilla(), x, y, z, count, dx, dy, dz, speed);
        return count;
    }
    public static boolean sendParticles(WorldServer level, EntityPlayerMP to, ParticleOptions what, boolean far, double x, double y, double z, int count, double dx, double dy, double dz, double speed) {
        // Coloured dust is one particle whose direction is its colour.
        if (what instanceof DustParticleOptions d) level.spawnParticle(to, EnumParticleTypes.REDSTONE, far, x, y, z, 0, Math.max(d.colour().x, 0.001), d.colour().y, d.colour().z, 1);
        else level.spawnParticle(to, what.vanilla(), far, x, y, z, count, dx, dy, dz, speed);
        return true;
    }

    // ------------------------------------------------------------------ planned block ticks. Liquids share them with all other blocks.
    public record Ticks(WorldServer level, boolean all) {
        public void copyAreaFrom(Ticks from, StructureBoundingBox area, Vec3i by) {
            if (!all) return;
            List<NextTickListEntry> found = from.level.getPendingBlockUpdates(grown(area), false);
            if (found == null) return;
            long then = from.level.getTotalWorldTime();
            for (NextTickListEntry e : found) if (area.isVecInside(e.position)) level.scheduleBlockUpdate(e.position.add(by), e.getBlock(), (int) Math.max(1, e.scheduledTime - then), e.priority);
        }
        public void clearArea(StructureBoundingBox area) {
            if (!all) return;
            List<NextTickListEntry> found = level.getPendingBlockUpdates(grown(area), true);
            long now = level.getTotalWorldTime();
            if (found != null) for (NextTickListEntry e : found) if (!area.isVecInside(e.position)) level.scheduleBlockUpdate(e.position, e.getBlock(), (int) Math.max(1, e.scheduledTime - now), e.priority);
        }
        /** The game leaves out the far edge. */
        private static StructureBoundingBox grown(StructureBoundingBox a) { return new StructureBoundingBox(a.minX, a.minY, a.minZ, a.maxX + 1, a.maxY + 1, a.maxZ + 1); }
    }
    public static Ticks getBlockTicks(WorldServer level) { return new Ticks(level, true); }
    public static Ticks getFluidTicks(WorldServer level) { return new Ticks(level, false); }

    // ------------------------------------------------------------------ chunks
    public static int getSectionsCount(Chunk chunk) { return chunk.getBlockStorageArray().length; }
    public static int getSectionYFromSectionIndex(Chunk chunk, int index) { return index; }
    public static LevelChunkSection getSection(Chunk chunk, int index) { return new LevelChunkSection(chunk.getBlockStorageArray()[index]); }
    public static void setUnsaved(Chunk chunk, boolean unsaved) { chunk.setModified(unsaved); }
    /** The highest block of that kind in a column, or -1. */
    public static int getHeight(Chunk chunk, Heightmap.Types type, int x, int z) {
        for (int y = chunk.getTopFilledSegment() + 15; y >= 0; y--) if (type.stops(chunk.getBlockState(x, y, z))) return y;
        return -1;
    }

    /** A structure that the game remembers. */
    public record Found(String id, StructureBoundingBox box) {}
    private static final Map<String, String> STRUCTURES = Map.of("Village", "minecraft:village", "Mineshaft", "minecraft:mineshaft", "Stronghold", "minecraft:stronghold", "Temple", "minecraft:temple",
            "Monument", "minecraft:monument", "Mansion", "minecraft:mansion", "Fortress", "minecraft:fortress", "EndCity", "minecraft:end_city");
    /** Finds structures of mods, in the same way. */
    public static final List<java.util.function.Function<Chunk, List<Found>>> MORE_STRUCTURES = new ArrayList<>();
    /** The structures that start in this chunk. */
    public static List<Found> structures(Chunk chunk) {
        List<Found> out = new ArrayList<>();
        STRUCTURES.forEach((file, id) -> {
            if (!(chunk.getWorld().getPerWorldStorage().getOrLoadData(MapGenStructureData.class, file) instanceof MapGenStructureData data)) return;
            NBTTagCompound one = data.getTagCompound().getCompoundTag(MapGenStructureData.formatChunkCoords(chunk.x, chunk.z));
            if (one.hasKey("BB", Constants.NBT.TAG_INT_ARRAY) && !one.getTagList("Children", Constants.NBT.TAG_COMPOUND).isEmpty()) out.add(new Found(id, new StructureBoundingBox(one.getIntArray("BB"))));
        });
        MORE_STRUCTURES.forEach(more -> out.addAll(more.apply(chunk)));
        return out;
    }
}
