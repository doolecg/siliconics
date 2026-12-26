package dev.siliconics.block;

import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * The boxes a {@link BoxSource} worked out last. Chunks are drawn on other threads, and one of those may still be working from
 * the old look when a new one arrives. What it made is then used once and not kept, or the block would stay out of date.
 */
public final class BoxCache {
    private volatile @Nullable List<ModelBox> known;
    private int look;

    public List<ModelBox> get(Supplier<List<ModelBox>> draw) {
        List<ModelBox> have = known;
        if (have != null) return have;
        int from;
        synchronized (this) { from = look; }
        List<ModelBox> made = draw.get();
        synchronized (this) { if (from == look) known = made; }
        return made;
    }

    /** Call after the look has changed, not before. */
    public synchronized void changed() {
        look++;
        known = null;
    }
}
