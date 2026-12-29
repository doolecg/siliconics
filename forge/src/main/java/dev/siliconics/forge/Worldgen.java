package dev.siliconics.forge;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.siliconics.Metals;
import dev.siliconics.Siliconics;
import dev.siliconics.mc.PackFiles;
import dev.siliconics.mc.Flat;
import dev.siliconics.mc.Levels;
import dev.siliconics.world.Milestones;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.CompressedStreamTools;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Mirror;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.gen.feature.WorldGenMinable;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.template.PlacementSettings;
import net.minecraft.world.gen.structure.template.Template;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.util.Constants;
import net.minecraftforge.fml.common.IWorldGenerator;

/**
 * Copper ore, and the ruins. A ruin is wider than what may be built while one chunk is filled, so each chunk builds its own part, and
 * where the ruin stands is worked out from the seed, as the game does with villages. Only its height is remembered, since that comes
 * from the land the first of its chunks found.
 */
final class Worldgen implements IWorldGenerator {
    private static final int COPPER_VEINS = 12, COPPER_SIZE = 9, COPPER_LOW = 16, COPPER_HIGH = 80;
    /** The widest ruin is 23 blocks, so it can reach into this many chunks. */
    private static final int REACH = 2, DEEPEST_FILL = 16, LOOK_EVERY = 40;

    private record Ruin(String name, List<String> biomes, int spacing, int separation, int salt, int shapes, int low, int high) {
        boolean buried() { return high > 0; }
        boolean likes(Biome biome) {
            for (String b : biomes) {
                if (b.contains(":") ? b.equals(String.valueOf(biome.getRegistryName())) : BiomeDictionary.hasType(biome, BiomeDictionary.Type.getType(b))) return true;
            }
            return biomes.isEmpty();
        }
    }
    private static final List<Ruin> RUINS = new ArrayList<>();
    static {
        try (var in = new InputStreamReader(Worldgen.class.getResourceAsStream("/data/siliconics/ruins.json"), StandardCharsets.UTF_8)) {
            JsonObject ruins = new JsonParser().parse(in).getAsJsonObject(), pack = PackFiles.one(Siliconics.ID, "ruins.json");
            if (pack != null) pack.entrySet().forEach(e -> ruins.add(e.getKey(), e.getValue()));
            for (Map.Entry<String, JsonElement> e : ruins.entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                if (o.size() == 0) continue;
                List<String> biomes = new ArrayList<>();
                o.getAsJsonArray("biomes").forEach(b -> biomes.add(b.getAsString()));
                RUINS.add(new Ruin(e.getKey(), biomes, o.get("spacing").getAsInt(), o.get("separation").getAsInt(), o.get("salt").getAsInt(), o.get("shapes").getAsInt(),
                        o.has("low") ? o.get("low").getAsInt() : 0, o.has("high") ? o.get("high").getAsInt() : 0));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        Levels.MORE_STRUCTURES.add(chunk -> chunk.getWorld() instanceof WorldServer level && level.provider.getDimension() == 0 ? Known.of(level).starting(chunk) : List.of());
    }

    @Override public void generate(Random random, int x, int z, World world, IChunkGenerator generator, IChunkProvider chunks) {
        if (world.provider.getDimension() != 0 || world.getWorldType() == WorldType.FLAT || !(world instanceof WorldServer level)) return;
        if (!Metals.otherCopper) {
            WorldGenMinable vein = new WorldGenMinable(Metals.COPPER_ORE.get().getDefaultState(), COPPER_SIZE);
            for (int i = 0; i < COPPER_VEINS; i++) vein.generate(world, random, new BlockPos(x * 16 + random.nextInt(16), COPPER_LOW + random.nextInt(COPPER_HIGH - COPPER_LOW), z * 16 + random.nextInt(16)));
        }
        if (!world.getWorldInfo().isMapFeaturesEnabled()) return;
        StructureBoundingBox here = new StructureBoundingBox(x * 16 + 8, 0, z * 16 + 8, x * 16 + 23, 255, z * 16 + 23);
        for (Ruin ruin : RUINS) for (int sx = x - REACH; sx <= x + 1; sx++) for (int sz = z - REACH; sz <= z + 1; sz++) build(level, ruin, sx, sz, here);
    }

    private static void build(WorldServer level, Ruin ruin, int sx, int sz, StructureBoundingBox here) {
        int rx = Math.floorDiv(sx, ruin.spacing), rz = Math.floorDiv(sz, ruin.spacing);
        Random random = new Random(rx * 341873128712L + rz * 132897987541L + level.getSeed() + ruin.salt);
        int room = ruin.spacing - ruin.separation;
        if (sx != rx * ruin.spacing + random.nextInt(room) || sz != rz * ruin.spacing + random.nextInt(room)) return;
        String shape = ruin.name + "_" + (1 + random.nextInt(ruin.shapes));
        Rotation turn = Rotation.values()[random.nextInt(4)];
        int deep = ruin.buried() ? ruin.low + random.nextInt(ruin.high - ruin.low) : 0;
        if (!ruin.likes(level.getBiomeProvider().getBiome(new BlockPos(sx * 16 + 8, 0, sz * 16 + 8)))) return;

        Template template = template(shape);
        BlockPos size = template.transformedSize(turn);
        StructureBoundingBox flat = new StructureBoundingBox(sx * 16, 0, sz * 16, sx * 16 + size.getX() - 1, 255, sz * 16 + size.getZ() - 1);
        if (!flat.intersectsWith(here)) return;
        StructureBoundingBox part = new StructureBoundingBox(Math.max(flat.minX, here.minX), 0, Math.max(flat.minZ, here.minZ), Math.min(flat.maxX, here.maxX), 255, Math.min(flat.maxZ, here.maxZ));
        Known known = Known.of(level);
        Place place = known.places.get(new Start(ruin.name, sx, sz));
        if (place == null) {
            int y = ruin.buried() ? deep : ground(level, part);
            place = new Place(ruin.name, new StructureBoundingBox(flat.minX, y, flat.minZ, flat.maxX, y + size.getY() - 1, flat.maxZ));
            known.add(sx, sz, place);
        }
        int y = place.box.minY;
        PlacementSettings how = new PlacementSettings().setRotation(turn).setBoundingBox(part).setIgnoreEntities(true);
        template.addBlocksToWorld(level, template.getZeroPositionWithTransform(new BlockPos(flat.minX, y, flat.minZ), Mirror.NONE, turn), how, 2);
        if (!ruin.buried()) stand(level, part, y);
    }

    /** The usual height of the land in this part. */
    private static int ground(World level, StructureBoundingBox part) {
        int sum = 0, count = 0;
        for (int x = part.minX; x <= part.maxX; x++) for (int z = part.minZ; z <= part.maxZ; z++, count++) sum += level.getTopSolidOrLiquidBlock(new BlockPos(x, 0, z)).getY() - 1;
        return Math.max(level.getSeaLevel() - 1, sum / count);
    }
    /** Earth under what would hang in the air. */
    private static void stand(World level, StructureBoundingBox part, int y) {
        for (int x = part.minX; x <= part.maxX; x++) for (int z = part.minZ; z <= part.maxZ; z++) {
            if (level.isAirBlock(new BlockPos(x, y, z))) continue;
            Biome biome = level.getBiome(new BlockPos(x, y, z));
            for (int down = 1; down <= DEEPEST_FILL; down++) {
                BlockPos at = new BlockPos(x, y - down, z);
                IBlockState there = level.getBlockState(at);
                if (!there.getMaterial().isReplaceable() && !there.getMaterial().isLiquid() && there.getMaterial() != net.minecraft.block.material.Material.LEAVES) break;
                level.setBlockState(at, biome.fillerBlock, 2);
            }
        }
    }

    private static final Map<String, Template> TEMPLATES = new HashMap<>();
    /** The files name blocks as newer versions do. */
    private static Template template(String name) {
        return TEMPLATES.computeIfAbsent(name, n -> {
            try (InputStream in = Worldgen.class.getResourceAsStream("/data/siliconics/structure/ruins/" + n + ".nbt")) {
                NBTTagCompound file = CompressedStreamTools.readCompressed(in);
                NBTTagList palette = file.getTagList("palette", Constants.NBT.TAG_COMPOUND), now = new NBTTagList();
                for (int i = 0; i < palette.tagCount(); i++) {
                    NBTTagCompound one = palette.getCompoundTagAt(i), properties = one.getCompoundTag("Properties");
                    List<String> with = new ArrayList<>();
                    for (String key : properties.getKeySet()) with.add(key + "=" + properties.getString(key));
                    IBlockState state = Flat.parse(one.getString("Name") + (with.isEmpty() ? "" : "[" + String.join(",", with) + "]"));
                    if (state == null) {
                        Siliconics.LOG.error("The ruin {} has a block {} that is not known here", n, one.getString("Name"));
                        state = Blocks.AIR.getDefaultState();
                    }
                    now.appendTag(NBTUtil.writeBlockState(new NBTTagCompound(), state));
                }
                file.setTag("palette", now);
                Template out = new Template();
                out.read(file);
                return out;
            } catch (IOException e) {
                throw new IllegalStateException("Could not read the ruin " + n, e);
            }
        });
    }

    // ------------------------------------------------------------------ where they are
    private record Start(String ruin, int x, int z) {}
    private record Place(String ruin, StructureBoundingBox box) {}

    /** Saved with the world. */
    public static final class Known extends WorldSavedData {
        private static final String FILE = "siliconics_ruins";
        private final Map<Start, Place> places = new LinkedHashMap<>();
        private final Map<ChunkPos, List<Place>> byChunk = new HashMap<>();
        public Known(String name) { super(name); }

        static Known of(WorldServer level) {
            Known known = (Known) level.getPerWorldStorage().getOrLoadData(Known.class, FILE);
            if (known == null) level.getPerWorldStorage().setData(FILE, known = new Known(FILE));
            return known;
        }
        private void put(int x, int z, Place place) {
            places.put(new Start(place.ruin, x, z), place);
            for (int cx = place.box.minX >> 4; cx <= place.box.maxX >> 4; cx++) for (int cz = place.box.minZ >> 4; cz <= place.box.maxZ >> 4; cz++) byChunk.computeIfAbsent(new ChunkPos(cx, cz), k -> new ArrayList<>()).add(place);
        }
        void add(int x, int z, Place place) { put(x, z, place); markDirty(); }

        List<Levels.Found> starting(Chunk chunk) {
            List<Levels.Found> out = new ArrayList<>();
            for (Place p : byChunk.getOrDefault(chunk.getPos(), List.of())) if (p.box.minX >> 4 == chunk.x && p.box.minZ >> 4 == chunk.z) out.add(new Levels.Found(Siliconics.ID + ":" + p.ruin, p.box));
            return out;
        }
        boolean at(BlockPos pos) {
            for (Place p : byChunk.getOrDefault(new ChunkPos(pos), List.of())) if (p.box.isVecInside(pos)) return true;
            return false;
        }

        @Override public void readFromNBT(NBTTagCompound tag) {
            NBTTagList all = tag.getTagList("ruins", Constants.NBT.TAG_COMPOUND);
            for (int i = 0; i < all.tagCount(); i++) {
                NBTTagCompound one = all.getCompoundTagAt(i);
                put(one.getInteger("x"), one.getInteger("z"), new Place(one.getString("ruin"), new StructureBoundingBox(one.getIntArray("box"))));
            }
        }
        @Override public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            NBTTagList all = new NBTTagList();
            places.forEach((start, place) -> {
                NBTTagCompound one = new NBTTagCompound();
                one.setString("ruin", place.ruin);
                one.setInteger("x", start.x);
                one.setInteger("z", start.z);
                one.setTag("box", place.box.toNBTTagIntArray());
                all.appendTag(one);
            });
            tag.setTag("ruins", all);
            return tag;
        }
    }

    /** The advancement for walking into one. */
    static void lookForFinders(MinecraftServer server) {
        if (server.getTickCounter() % LOOK_EVERY != 0) return;
        for (EntityPlayerMP p : server.getPlayerList().getPlayers()) if (p.dimension == 0 && Known.of(p.getServerWorld()).at(p.getPosition())) Milestones.reached(p, Milestones.RUINS_FOUND);
    }
}
