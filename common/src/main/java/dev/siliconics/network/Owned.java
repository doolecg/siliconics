package dev.siliconics.network;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A block entity that remembers who placed it. */
public interface Owned {
    @Nullable UUID owner();
    void owner(UUID owner);
}
