package dev.siliconics.pocket;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.ChunkPos;

/**
 * A world on a disk: the blocks that stood over a pad. Each one has a plot of its own in the pocket dimension, where a closed
 * shell keeps it apart from the others.
 *
 * @param blocks how many blocks were in it when it was stored
 */
public record Pocket(int id, int width, int height, int depth, int blocks) {
    public static final Codec<Pocket> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(Pocket::id),
            Codec.INT.fieldOf("width").forGetter(Pocket::width), Codec.INT.fieldOf("height").forGetter(Pocket::height), Codec.INT.fieldOf("depth").forGetter(Pocket::depth),
            Codec.INT.fieldOf("blocks").forGetter(Pocket::blocks)).apply(i, Pocket::new));
    public static final StreamCodec<ByteBuf, Pocket> STREAM = StreamCodec.composite(ByteBufCodecs.VAR_INT, Pocket::id, ByteBufCodecs.VAR_INT, Pocket::width,
            ByteBufCodecs.VAR_INT, Pocket::height, ByteBufCodecs.VAR_INT, Pocket::depth, ByteBufCodecs.VAR_INT, Pocket::blocks, Pocket::new);

    /** Far enough apart that a player in one plot does not load the next. */
    private static final int APART = 512, ROW = 4_096, FLOOR = 64;

    static int idAt(BlockPos pos) { return Math.floorDiv(pos.getZ(), APART) * ROW + Math.floorDiv(pos.getX(), APART); }

    public Vec3i size() { return new Vec3i(width, height, depth); }
    public int volume() { return width * height * depth; }
    /** The lowest corner of the shell. */
    BlockPos corner() { return new BlockPos(id % ROW * APART, FLOOR, id / ROW * APART); }
    /** The lowest corner of the space inside. */
    public BlockPos low() { return corner().offset(1, 1, 1); }
    boolean holds(BlockPos pos) {
        BlockPos d = pos.subtract(low());
        return d.getX() >= 0 && d.getY() >= 0 && d.getZ() >= 0 && d.getX() < width && d.getY() < height && d.getZ() < depth;
    }

    List<ChunkPos> chunks() {
        ChunkPos from = ChunkPos.containing(corner()), to = ChunkPos.containing(corner().offset(width + 1, 0, depth + 1));
        List<ChunkPos> out = new ArrayList<>();
        for (int x = from.x(); x <= to.x(); x++) for (int z = from.z(); z <= to.z(); z++) out.add(new ChunkPos(x, z));
        return out;
    }

    public int qubits() { return (int) Math.ceil((double) volume() / Pockets.BLOCKS_PER_QUBIT.get()); }
    public double ramMb() { return volume() * Pockets.RAM_PER_BLOCK.get(); }
    /** FE a tick while it runs. */
    public long running() { return volume() * Pockets.RUN_FE.get(); }
    /** FE to bring this many blocks on to a disk or off it. */
    static long moving(int blocks) { return Pockets.BASE_FE.get() + blocks * Pockets.MOVE_FE.get(); }
}
