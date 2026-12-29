package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** A place in one of the worlds. */
public record GlobalPos(ResourceKey<World> dimension, BlockPos pos) {
    public static final Codec<GlobalPos> CODEC = RecordCodecBuilder.create(i -> i.group(ResourceKey.codec(Registries.DIMENSION).fieldOf("dimension").forGetter(GlobalPos::dimension),
            GameCodecs.BLOCK_POS.fieldOf("pos").forGetter(GlobalPos::pos)).apply(i, GlobalPos::of));
    public static final StreamCodec<ByteBuf, GlobalPos> STREAM_CODEC = StreamCodec.composite(GameCodecs.ID_STREAM, g -> g.dimension.location(), GameCodecs.BLOCK_POS_STREAM, GlobalPos::pos,
            (id, pos) -> of(ResourceKey.create(Registries.DIMENSION, id), pos));
    public static GlobalPos of(ResourceKey<World> dimension, BlockPos pos) { return new GlobalPos(dimension, pos); }
}
