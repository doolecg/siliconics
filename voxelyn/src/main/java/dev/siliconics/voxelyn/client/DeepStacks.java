package dev.siliconics.voxelyn.client;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.minecraft.util.Util;

/**
 * Lets the stacks of the game's worker threads grow before it compiles its shaders on them. The shader compiler goes about
 * 100 KB deep and calls Java from there. On Windows the stack sometimes failed to grow at that point, and the game was gone
 * without a report while it loaded: 8 times in 92 starts with this mod, and never in 51 without it.
 */
final class DeepStacks {
    private DeepStacks() {}

    /** Far more than the shader compiler needs, and well below the 1 MB that a thread has. */
    private static final int CALLS = 2_500;

    static void grow() {
        int workers = Util.maxAllowedExecutorThreads();
        // Each waits for the others, so that no worker takes two of these and leaves another without.
        CountDownLatch together = new CountDownLatch(workers);
        for (int i = 0; i < workers; i++) Util.backgroundExecutor().execute(() -> {
            down(CALLS, 1, 2, 3, 4);
            together.countDown();
            try {
                together.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private static long down(int left, long a, long b, long c, long d) { return left == 0 ? a : down(left - 1, b, c, d, a) + b + c + d; }
}
