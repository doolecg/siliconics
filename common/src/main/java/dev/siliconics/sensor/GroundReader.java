package dev.siliconics.sensor;

import dev.siliconics.core.sensor.Survey;
import dev.siliconics.mc.Heightmap;
import dev.siliconics.mc.LevelChunkSection;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.States;
import dev.siliconics.mc.Tags;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.gen.structure.StructureBoundingBox;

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
    static boolean read(Chunk chunk, int slice, boolean[] ground, Survey into) {
        if (slice == 0) structures(chunk, into);
        LevelChunkSection section = Levels.getSection(chunk, slice);
        int x0 = chunk.getPos().getXStart(), z0 = chunk.getPos().getZStart(), y0 = Positions.sectionToBlockCoord(Levels.getSectionYFromSectionIndex(chunk, slice)), highest = Integer.MIN_VALUE;
        boolean ores = section.maybeHas(GroundReader::ore), open = Sensing.OPEN_SPACE.get();
        for (int x = 0; x < WIDE; x++) for (int z = 0; z < WIDE; z++) {
            int floor = Levels.getHeight(chunk, Heightmap.Types.OCEAN_FLOOR, x, z);
            highest = Math.max(highest, floor);
            // The floor takes leaves for ground, and what lies under a tree is no cave.
            int surface = Math.min(floor, Levels.getHeight(chunk, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z)), column = z * WIDE + x;
            for (int y = 0; y < WIDE; y++) {
                IBlockState s = section.getBlockState(x, y, z);
                if (!States.isAir(s)) {
                    ground[column] = true;
                    if (ores && ore(s)) into.add(kind(s), x0 + x, y0 + y, z0 + z);
                } else if (open && ground[column] && y0 + y < surface - DEEP) into.add(Survey.OPEN, x0 + x, y0 + y, z0 + z);
            }
        }
        return slice + 1 >= Levels.getSectionsCount(chunk) || y0 + WIDE > highest;
    }
    private static boolean ore(IBlockState s) { return States.is(s, Sensing.ORES) && !States.is(s, Sensing.NOT_SENSED); }

    /** What an ore counts as: the first tag {@code c:ores/<name>} by name, so that its stone and deepslate kinds are one, or the block. */
    static String kind(IBlockState ore) {
        return States.getTags(ore).map(t -> t.location()).filter(id -> id.getNamespace().equals("c") && id.getPath().startsWith(TAGS)).map(Object::toString).sorted().findFirst()
                .orElseGet(() -> States.id(ore).toString());
    }

    private static void structures(Chunk chunk, Survey into) {
        for (Levels.Found found : Levels.structures(chunk)) {
            if (!Tags.names(Sensing.SENSED).contains(found.id())) continue;
            StructureBoundingBox box = found.box();
            BlockPos middle = Positions.centre(box);
            into.add(new Survey.Place(found.id(), box.minX, box.minZ, box.maxX, box.maxZ, middle.getX(), middle.getY(), middle.getZ()));
        }
    }
}
