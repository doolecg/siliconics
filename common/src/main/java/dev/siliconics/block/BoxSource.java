package dev.siliconics.block;

import java.util.List;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * A block entity whose look is a list of boxes. The list is read while chunks are being drawn on other threads, so it must be
 * an unmodifiable list that is replaced as a whole. {@link BoxCache} keeps one.
 */
public interface BoxSource {
    List<ModelBox> boxes();
    /** A block whose model is drawn in place of the boxes, or null. */
    default @Nullable BlockState cover() { return null; }
}
