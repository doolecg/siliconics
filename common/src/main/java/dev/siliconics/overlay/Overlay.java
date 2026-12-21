package dev.siliconics.overlay;

import java.util.function.Consumer;
import net.minecraft.network.chat.Component;

/**
 * A block entity or a cable part that says something when a player looks at it. It is asked on the server.
 * A new block joins the overlay by implementing this.
 */
public interface Overlay {
    /** Adds what matters most first, because only the first {@link Overlays#MOST} lines are shown. */
    void lines(Look look, Consumer<Component> out);
}
