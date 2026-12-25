package dev.siliconics.neoforge;

import dev.siliconics.platform.ResourcePort;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import org.jspecify.annotations.Nullable;

/** The storage networks of other mods, seen through the side of one of their blocks. Each mod that is there adds one of these. */
public interface StorageNetworks {
    List<StorageNetworks> ALL = new ArrayList<>();

    /** A lasting view of one side of one block, which is asked often and so has to be cheap. */
    Link link(ServerLevel level, BlockPos pos, Direction side);

    /** All that the network behind that side keeps, or null while there is none. The ports say so by {@link ResourcePort#foreign}. */
    interface Link {
        @Nullable ResourcePort items();
        @Nullable ResourcePort fluids();
    }
}
