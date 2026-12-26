package dev.siliconics.sensor;

import dev.siliconics.core.sensor.Survey;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Reads the land for a sensor, one slice of a chunk at a time. */
final class GroundReader {
    private GroundReader() {}

    static final int WIDE = 16, COLUMNS = WIDE * WIDE;
    /** Air has to be further below the surface than this to count as underground. */
    private static final int DEEP = 4;
    private static final String TAGS = "ores/";

    /**
     * Reads one slice, 16 blocks high, from the bottom up.
     *
     * @param ground for each column whether something solid lies below the slice. Hand the same array back for the next one.
     * @return true once the chunk is finished
     */
    static boolean read(LevelChunk chunk, int slice, boolean[] ground, Survey into) {
        if (slice == 0) structures(chunk, into);
        LevelChunkSection section = chunk.getSection(slice);
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ(), y0 = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(slice)), highest = Integer.MIN_VALUE;
        boolean ores = section.maybeHas(GroundReader::ore), open = Sensing.OPEN_SPACE.get();
        for (int x = 0; x < WIDE; x++) for (int z = 0; z < WIDE; z++) {
            int floor = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
            highest = Math.max(highest, floor);
            // The floor takes leaves for ground, and what lies under a tree is no cave.
            int surface = Math.min(floor, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)), column = z * WIDE + x;
            for (int y = 0; y < WIDE; y++) {
                BlockState s = section.getBlockState(x, y, z);
                if (!s.isAir()) {
                    ground[column] = true;
                    if (ores && ore(s)) into.add(kind(s), x0 + x, y0 + y, z0 + z);
                } else if (open && ground[column] && y0 + y < surface - DEEP) into.add(Survey.OPEN, x0 + x, y0 + y, z0 + z);
            }
        }
        return slice + 1 >= chunk.getSectionsCount() || y0 + WIDE > highest;
    }
    private static boolean ore(BlockState s) { return s.is(Sensing.ORES) && !s.is(Sensing.NOT_SENSED); }

    /** What an ore counts as: the first tag {@code c:ores/<name>} by name, so that its stone and deepslate kinds are one, or the block. */
    static String kind(BlockState ore) {
        return ore.typeHolder().tags().map(t -> t.location()).filter(id -> id.getNamespace().equals("c") && id.getPath().startsWith(TAGS)).map(Object::toString).sorted().findFirst()
                .orElseGet(() -> BuiltInRegistries.BLOCK.getKey(ore.getBlock()).toString());
    }

    private static void structures(LevelChunk chunk, Survey into) {
        var all = chunk.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE);
        chunk.getAllStarts().forEach((structure, start) -> {
            if (start.getPieces().isEmpty() || !all.wrapAsHolder(structure).is(Sensing.SENSED)) return;
            BoundingBox box = start.getBoundingBox();
            BlockPos middle = box.getCenter();
            into.add(new Survey.Place(String.valueOf(all.getKey(structure)), box.minX(), box.minZ(), box.maxX(), box.maxZ(), middle.getX(), middle.getY(), middle.getZ()));
        });
    }
}
