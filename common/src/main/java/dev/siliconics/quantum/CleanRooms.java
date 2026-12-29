package dev.siliconics.quantum;

import dev.siliconics.cable.CableBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.core.Cell;
import dev.siliconics.core.clean.BlockRole;
import dev.siliconics.core.clean.CleanSettings;
import dev.siliconics.core.clean.RoomCheck;
import dev.siliconics.mc.BlockStateProperties;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.ResourceKey;
import dev.siliconics.mc.States;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** The clean rooms of the loaded world. */
public final class CleanRooms {
    private CleanRooms() {}

    private static final int CHUNK_RADIUS = (CleanSettings.DEFAULT.maxSide() / 2 + 15) / 16;
    private static final Map<ResourceKey<World>, Map<Long, Set<CleanController>>> LOADED = new HashMap<>();

    static void add(CleanController c) {
        LOADED.computeIfAbsent(Levels.dimension(c.getWorld()), k -> new HashMap<>())
                .computeIfAbsent(Positions.chunkLong(c.getPos()), k -> new LinkedHashSet<>()).add(c);
    }

    static void remove(CleanController c) {
        var chunks = LOADED.get(Levels.dimension(c.getWorld()));
        if (chunks == null) return;
        long key = Positions.chunkLong(c.getPos());
        Set<CleanController> here = chunks.get(key);
        if (here != null && here.remove(c) && here.isEmpty()) chunks.remove(key);
    }

    static void clear() { LOADED.clear(); }

    /** The controller of the clean room that {@code pos} is inside and that is clean enough for quantum work, or null. */
    static @Nullable CleanController cleanRoom(WorldServer level, BlockPos pos, BlockPos also) {
        var chunks = LOADED.get(Levels.dimension(level));
        if (chunks == null) return null;
        ChunkPos chunk = new ChunkPos(pos);
        for (int x = -CHUNK_RADIUS; x <= CHUNK_RADIUS; x++) for (int z = -CHUNK_RADIUS; z <= CHUNK_RADIUS; z++) {
            for (CleanController c : chunks.getOrDefault(ChunkPos.asLong(chunk.x + x, chunk.z + z), Set.of())) {
                if (c.getWorld() == level && !c.isInvalid() && c.inside(pos) && c.inside(also) && c.clean()) return c;
            }
        }
        return null;
    }

    /** Whether {@code pos} is inside a clean room that is clean enough for quantum work. */
    public static boolean cleanAt(WorldServer level, BlockPos pos) { return cleanRoom(level, pos, pos) != null; }

    /** Call when a block a room may be made of has changed. */
    public static void changed(World level, BlockPos pos) {
        if (level.isRemote) return;
        var chunks = LOADED.get(Levels.dimension(level));
        if (chunks == null) return;
        ChunkPos chunk = new ChunkPos(pos);
        for (int x = -CHUNK_RADIUS; x <= CHUNK_RADIUS; x++) for (int z = -CHUNK_RADIUS; z <= CHUNK_RADIUS; z++) {
            for (CleanController c : chunks.getOrDefault(ChunkPos.asLong(chunk.x + x, chunk.z + z), Set.of())) {
                if (c.getWorld() == level) c.blockChanged(pos);
            }
        }
    }

    public static BlockRole role(World level, BlockPos pos) {
        IBlockState state = level.getBlockState(pos);
        // A wall that cables go through is as good as what it looks like. It has no filter and no door in it.
        if (state.getBlock() instanceof CableBlock && level.getTileEntity(pos) instanceof CableEntity c && c.cover() != null) {
            if (States.is(c.cover(), Quantum.WALLS)) return BlockRole.WALL;
            if (States.is(c.cover(), Quantum.CLEAN_GLASS.get())) return BlockRole.GLASS;
        }
        if (States.isAir(state)) return BlockRole.AIR;
        if (States.is(state, Quantum.CONTROLLER.block().get())) return BlockRole.CONTROLLER;
        if (States.is(state, Quantum.CLEAN_GLASS.get())) return BlockRole.GLASS;
        if (state.getBlock() == Quantum.CLEAN_DOOR.get()) return state.getActualState(level, pos).getValue(BlockStateProperties.OPEN) ? BlockRole.OPEN_DOOR : BlockRole.DOOR;
        if (States.is(state, Quantum.CLEAN_FILTER.get())) return BlockRole.FILTER;
        if (States.is(state, Quantum.WALLS)) return BlockRole.WALL;
        if (States.is(state, Quantum.DIRTY)) return BlockRole.DIRTY;
        return state.getMaterial().isLiquid() ? BlockRole.OTHER : BlockRole.ALLOWED;
    }

    static Cell cell(BlockPos pos) { return new Cell(pos.getX(), pos.getY(), pos.getZ()); }

    /** Reads the whole room under the controller at {@code controller} at once. Controllers spread the same work over ticks. */
    public static RoomCheck check(WorldServer level, BlockPos controller) {
        return RoomCheck.of(c -> role(level, new BlockPos(c.x(), c.y(), c.z())), cell(controller), Quantum.cleanSettings());
    }
}
