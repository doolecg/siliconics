package dev.siliconics.automation;

import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.ResourcePort;
import java.util.function.LongSupplier;
import org.jspecify.annotations.Nullable;

/** A device that scripts of a computer can work on once the player has given it a name. */
public interface TaskHost {
    NetDevice device();
    /** What it gives access to, or null if it takes no such things. {@code side} is a side of the block, or empty for the usual one. */
    @Nullable ResourcePort port(String side, boolean fluid);
    /** Whether redstone comes in. */
    boolean signalled();
    /** Holds a redstone signal on or lets go of it. Returns false if it cannot give one. */
    boolean hold(boolean on);
    /** Runs a move between this and storage, so that it cannot move into itself. */
    default long closed(LongSupplier move) { return move.getAsLong(); }
    /** Whether both give access to one block. */
    default boolean same(TaskHost other) { return other == this; }
}
