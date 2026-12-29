package dev.siliconics.mc;

import java.util.function.ToIntFunction;
import net.minecraft.block.SoundType;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import org.jspecify.annotations.Nullable;

/** How a block behaves, set once when it is made. */
public final class BlockProperties {
    @FunctionalInterface public interface StatePredicate { boolean test(IBlockState state, IBlockAccess level, BlockPos pos); }
    @FunctionalInterface public interface SpawnPredicate { boolean test(IBlockState state, IBlockAccess level, BlockPos pos, @Nullable Object kind); }
    float hardness, resistance;
    SoundType sound = SoundType.STONE;
    boolean occludes = true, drops = true;
    ToIntFunction<IBlockState> light = s -> 0;
    @Nullable StatePredicate conducts, suffocates;
    @Nullable SpawnPredicate spawns;
    private BlockProperties() {}
    public static BlockProperties of() { return new BlockProperties(); }
    public BlockProperties strength(float hardness, float resistance) { this.hardness = hardness; this.resistance = resistance; return this; }
    public BlockProperties sound(SoundType sound) { this.sound = sound; return this; }
    public BlockProperties noOcclusion() { occludes = false; return this; }
    public BlockProperties noLootTable() { drops = false; return this; }
    /** Shapes are never remembered on this line. */
    public BlockProperties dynamicShape() { return this; }
    public BlockProperties lightLevel(ToIntFunction<IBlockState> light) { this.light = light; return this; }
    public BlockProperties isRedstoneConductor(StatePredicate p) { conducts = p; return this; }
    public BlockProperties isSuffocating(StatePredicate p) { suffocates = p; return this; }
    /** The game asks {@link #isSuffocating} for this on 1.12.2. */
    public BlockProperties isViewBlocking(StatePredicate p) { return this; }
    public BlockProperties isValidSpawn(SpawnPredicate p) { spawns = p; return this; }
}
