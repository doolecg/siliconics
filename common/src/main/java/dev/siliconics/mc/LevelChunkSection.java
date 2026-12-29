package dev.siliconics.mc;

import java.util.function.Predicate;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.jspecify.annotations.Nullable;

/** Sixteen layers of a chunk, which may be all air. */
public record LevelChunkSection(@Nullable ExtendedBlockStorage of) {
    public IBlockState getBlockState(int x, int y, int z) { return of == null ? Blocks.AIR.getDefaultState() : of.get(x, y, z); }
    /** Whether a block like this may be in here. 1.12.2 keeps no list that could be asked, so only empty sections say no. */
    public boolean maybeHas(Predicate<IBlockState> that) { return of != null && !of.isEmpty(); }
}
