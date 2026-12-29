package dev.siliconics.block;

import net.minecraft.util.ITickable;
import net.minecraft.world.WorldServer;

/** A machine that does something each tick. The game asks the block entity itself for that. */
public interface Ticks extends ITickable {
    void serverTick(WorldServer level);
    /** The level it stands in when that is a server's, or null. */
    @org.jspecify.annotations.Nullable WorldServer serverLevel();
    @Override default void update() { if (serverLevel() instanceof WorldServer level) serverTick(level); }
}
