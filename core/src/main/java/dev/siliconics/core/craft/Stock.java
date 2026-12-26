package dev.siliconics.core.craft;

import dev.siliconics.core.ResKey;

/** A frozen copy of what a network holds, so that planning can read it away from the main thread. */
public interface Stock {
    long count(ResKey key);
}
