package dev.siliconics.quantum;

import dev.siliconics.cable.CableBlock;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.core.Cell;
import dev.siliconics.core.clean.BlockRole;
import dev.siliconics.core.clean.CleanSettings;
import dev.siliconics.core.clean.RoomCheck;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jspecify.annotations.Nullable;

/** The clean rooms of the loaded world. */
public final class CleanRooms {
    private CleanRooms() {}

    private static final int CHUNK_RADIUS = (CleanSettings.DEFAULT.maxSide() / 2 + 15) / 16;
    private static final Map<ResourceKey<Level>, Map<Long, Set<CleanController>>> LOADED = new HashMap<>();

    static void add(CleanController c) {
        LOADED.computeIfAbsent(c.getLevel().dimension(), k -> new HashMap<>())
                .computeIfAbsent(ChunkPos.pack(c.getBlockPos()), k -> new LinkedHashSet<>()).add(c);
    }

    static void remove(CleanController c) {
        var chunks = LOADED.get(c.getLevel().dimension());
        if (chunks == null) return;
        long key = ChunkPos.pack(c.getBlockPos());
        Set<CleanController> here = chunks.get(key);
        if (here != null && here.remove(c) && here.isEmpty()) chunks.remove(key);
    }

    static void clear() { LOADED.clear(); }

    /** The controller of the clean room that {@code pos} is inside and that is clean enough for quantum work, or null. */
    static @Nullable CleanController cleanRoom(ServerLevel level, BlockPos pos, BlockPos also) {
        var chunks = LOADED.get(level.dimension());
        if (chunks == null) return null;
        ChunkPos chunk = ChunkPos.containing(pos);
        for (int x = -CHUNK_RADIUS; x <= CHUNK_RADIUS; x++) for (int z = -CHUNK_RADIUS; z <= CHUNK_RADIUS; z++) {
            for (CleanController c : chunks.getOrDefault(ChunkPos.pack(chunk.x() + x, chunk.z() + z), Set.of())) {
                if (c.getLevel() == level && !c.isRemoved() && c.inside(pos) && c.inside(also) && c.clean()) return c;
            }
        }
        return null;
    }

    /** Whether {@code pos} is inside a clean room that is clean enough for quantum work. */
    public static boolean cleanAt(ServerLevel level, BlockPos pos) { return cleanRoom(level, pos, pos) != null; }

    /** Call when a block a room may be made of has changed. */
    public static void changed(Level level, BlockPos pos) {
        if (level.isClientSide()) return;
        var chunks = LOADED.get(level.dimension());
        if (chunks == null) return;
        ChunkPos chunk = ChunkPos.containing(pos);
        for (int x = -CHUNK_RADIUS; x <= CHUNK_RADIUS; x++) for (int z = -CHUNK_RADIUS; z <= CHUNK_RADIUS; z++) {
            for (CleanController c : chunks.getOrDefault(ChunkPos.pack(chunk.x() + x, chunk.z() + z), Set.of())) {
                if (c.getLevel() == level) c.blockChanged(pos);
            }
        }
    }

    public static BlockRole role(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        // A wall that cables go through is as good as what it looks like. It has no filter and no door in it.
        if (state.getBlock() instanceof CableBlock && level.getBlockEntity(pos) instanceof CableEntity c && c.cover() != null) {
            if (c.cover().is(Quantum.WALLS)) return BlockRole.WALL;
            if (c.cover().is(Quantum.CLEAN_GLASS.get())) return BlockRole.GLASS;
        }
        if (state.isAir()) return BlockRole.AIR;
        if (state.is(Quantum.CONTROLLER.block().get())) return BlockRole.CONTROLLER;
        if (state.is(Quantum.CLEAN_GLASS.get())) return BlockRole.GLASS;
        if (state.is(Quantum.CLEAN_DOOR.get())) return state.getValue(BlockStateProperties.OPEN) ? BlockRole.OPEN_DOOR : BlockRole.DOOR;
        if (state.is(Quantum.CLEAN_FILTER.get())) return BlockRole.FILTER;
        if (state.is(Quantum.WALLS)) return BlockRole.WALL;
        if (state.is(Quantum.DIRTY)) return BlockRole.DIRTY;
        return state.getBlock() instanceof LiquidBlock ? BlockRole.OTHER : BlockRole.ALLOWED;
    }

    static Cell cell(BlockPos pos) { return new Cell(pos.getX(), pos.getY(), pos.getZ()); }

    /** Reads the whole room under the controller at {@code controller} at once. Controllers spread the same work over ticks. */
    public static RoomCheck check(ServerLevel level, BlockPos controller) {
        return RoomCheck.of(c -> role(level, new BlockPos(c.x(), c.y(), c.z())), cell(controller), Quantum.cleanSettings());
    }
}
