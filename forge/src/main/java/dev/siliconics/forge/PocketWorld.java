package dev.siliconics.forge;

import dev.siliconics.mc.Levels;
import dev.siliconics.pocket.Pockets;
import java.util.List;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Biomes;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.DimensionType;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.biome.BiomeProviderSingle;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraftforge.common.DimensionManager;
import org.jspecify.annotations.Nullable;

/** The world that stored worlds run in: always night, with nothing in it but them. */
public final class PocketWorld extends WorldProvider {
    private static DimensionType type;

    static void register() {
        int id = Pockets.DIMENSION.get();
        type = DimensionType.register("siliconics_pocket", "_siliconics_pocket", id, PocketWorld.class, false);
        DimensionManager.registerDimension(id, type);
        Levels.name(id, Pockets.LEVEL);
    }

    @Override protected void init() {
        biomeProvider = new BiomeProviderSingle(Biomes.VOID);
        hasSkyLight = false;
    }
    @Override protected void generateLightBrightnessTable() {
        float ambient = 0.1f;
        for (int i = 0; i <= 15; i++) {
            float dark = 1 - i / 15f;
            lightBrightnessTable[i] = (1 - dark) / (dark * 3 + 1) * (1 - ambient) + ambient;
        }
    }
    @Override public DimensionType getDimensionType() { return type; }
    @Override public boolean canRespawnHere() { return false; }
    @Override public boolean isSurfaceWorld() { return false; }
    @Override public float calculateCelestialAngle(long time, float part) { return 0.5f; }
    @Override public IChunkGenerator createChunkGenerator() { return new Empty(world); }

    private record Empty(World world) implements IChunkGenerator {
        @Override public Chunk generateChunk(int x, int z) {
            Chunk out = new Chunk(world, x, z);
            java.util.Arrays.fill(out.getBiomeArray(), (byte) Biome.getIdForBiome(Biomes.VOID));
            return out;
        }
        @Override public void populate(int x, int z) {}
        @Override public boolean generateStructures(Chunk chunk, int x, int z) { return false; }
        @Override public List<Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType kind, BlockPos pos) { return List.of(); }
        @Override public @Nullable BlockPos getNearestStructurePos(World world, String name, BlockPos pos, boolean unexplored) { return null; }
        @Override public void recreateStructures(Chunk chunk, int x, int z) {}
        @Override public boolean isInsideStructure(World world, String name, BlockPos pos) { return false; }
    }
}
