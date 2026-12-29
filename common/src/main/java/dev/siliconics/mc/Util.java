package dev.siliconics.mc;

import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.util.ResourceLocation;
import org.jspecify.annotations.Nullable;

public final class Util {
    private Util() {}
    private static final ExecutorService BACKGROUND = Executors.newFixedThreadPool(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() - 2)), r -> {
        Thread t = new Thread(r, "Siliconics planner");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });
    public static ExecutorService backgroundExecutor() { return BACKGROUND; }
    public static long getMillis() { return System.nanoTime() / 1_000_000; }
    public static String makeDescriptionId(String kind, @Nullable ResourceLocation id) { return id == null ? kind + ".unregistered_sadface" : kind + "." + id.getNamespace() + "." + id.getPath().replace('/', '.'); }
    public static <T> void shuffle(List<T> all, Random by) { Collections.shuffle(all, by); }
}
