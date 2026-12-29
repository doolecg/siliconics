package dev.siliconics.cable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.mc.ByteBufCodecs;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Registries;
import dev.siliconics.mc.RegistryFriendlyByteBuf;
import dev.siliconics.mc.ResourceKey;
import dev.siliconics.mc.StreamCodec;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** A cable being laid: the points it has been given so far, in order. The first is a plug. */
public record LayState(ResourceKey<World> level, List<Point> points) {
    /**
     * @param cell the cable block
     * @param side the side of that block to plug into, or empty for a point the cable only has to pass
     * @param y    how high on that side the player clicked, 0 to 1, to pick a unit of a rack
     * @param join the run in that block to join the cable to, or empty
     */
    public record Point(BlockPos cell, Optional<EnumFacing> side, double y, Optional<Integer> join) {
        public Point(BlockPos cell, Optional<EnumFacing> side, double y) { this(cell, side, y, Optional.empty()); }
        /** Whether a cable may start or end here. */
        public boolean ends() { return side.isPresent() || join.isPresent(); }
        static final Codec<Point> CODEC = RecordCodecBuilder.create(i -> i.group(
                GameCodecs.BLOCK_POS.fieldOf("cell").forGetter(Point::cell), GameCodecs.DIRECTION.optionalFieldOf("side").forGetter(Point::side),
                Codec.DOUBLE.optionalFieldOf("y", 0.0).forGetter(Point::y), Codec.INT.optionalFieldOf("join").forGetter(Point::join)).apply(i, Point::new));
    }

    public static final Codec<LayState> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceKey.codec(Registries.DIMENSION).fieldOf("level").forGetter(LayState::level), Point.CODEC.listOf().fieldOf("points").forGetter(LayState::points)).apply(i, LayState::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, LayState> STREAM = ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public LayState { points = List.copyOf(points); }

    public LayState with(Point p) {
        List<Point> next = new ArrayList<>(points);
        next.add(p);
        return new LayState(level, next);
    }
}
