package dev.siliconics.whole;

import dev.siliconics.mc.BaseBlockEntity;
import net.minecraft.util.math.BlockPos;

/**
 * Keeps which piece of a large model a frame, casing or pane shows, and how its lamps burn: 1.12.2 saves only sixteen states of
 * a block. It never ticks. It starts plain, so a frame or pane that is copied out of a structure shows no piece.
 */
public final class PieceEntity extends BaseBlockEntity {
    /** For the game, which makes one this way when it reads a chunk. */
    public PieceEntity() { this(BlockPos.ORIGIN); }
    public PieceEntity(BlockPos pos) { super(Wholes.PIECE.get(), pos, null); }
}
