package dev.siliconics.test;

import dev.siliconics.Keys;
import dev.siliconics.Saves;
import dev.siliconics.automation.MemoryReader;
import dev.siliconics.core.ResKey;
import dev.siliconics.core.net.NetGraph;
import dev.siliconics.network.Network;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Storage;
import dev.siliconics.practice.Builder;
import dev.siliconics.practice.Stations;
import java.lang.reflect.Field;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.DimensionDataStorage;

/** An active example base, using real chunk unloads and fresh reads of the mod's saved data. */
final class SoakTest {
    private static final int MINUTE = 1_200, WARM_UP = 240, SAMPLE = 200, UNLOAD_LIMIT = 600;
    private static final int TOWER = -10, READER = 10, IMPORT = 14, STOCK = 18;
    private static final String RECIPE = "siliconics:recipe_file";
    private static final Map<String, Integer> STOCKED = Map.of("bread", 192, "torch", 192, "cobblestone", 600);

    static void register(String minutes) {
        int ticks = Math.multiplyExact(Integer.parseInt(minutes), MINUTE);
        if (ticks <= 0) throw new IllegalArgumentException("soak must be a positive number of game minutes");
        int stretch = Math.min(5 * MINUTE, ticks / 2);
        int cycles = Math.ceilDiv(ticks, stretch);
        int timeout = Math.addExact(ticks, Math.multiplyExact(cycles + 1, WARM_UP + SAMPLE + UNLOAD_LIMIT));
        SharedGameTests.alone("soak", timeout, h -> new SoakTest(h, ticks, stretch).start());
    }

    private final Bench b;
    private final GameTestHelper h;
    private final ServerLevel level;
    private final int stretch;
    private final Map<String, Long> expected = new LinkedHashMap<>();
    private int remaining, restarts;
    private long circulated;
    private boolean loaded;
    private Snapshot baseline;

    private SoakTest(GameTestHelper h, int ticks, int stretch) {
        this.h = h;
        b = new Bench(h);
        level = h.getLevel();
        remaining = ticks;
        this.stretch = stretch;
    }

    private void start() {
        // Bench moves its player with setPos, which leaves the chunk tickets at the login position.
        level.getChunkSource().move(b.player);
        // This version of the game keeps the chunks round the spawn loaded, and the example base stands there.
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0, level.getServer());
        var stations = new Stations(b.player);
        force(true);
        stations.run("fill -17 -60 -4 21 -52 8 air");
        stations.run("fill -17 -61 -4 21 -61 8 smooth_stone");
        stations.run("fill -17 -60 -3 21 -57 -3 gray_concrete");
        stations.baseAtOrigin();
        after(WARM_UP, () -> {
            // The fabricators make only what the drives know, and the stock card orders bread.
            int recipes = ((MemoryReader) level.getBlockEntity(Builder.at(READER))).install();
            b.check(recipes > 0, "the reader put no recipe on the drives");
            expected.put(RECIPE, (long) recipes);
            STOCKED.forEach((name, count) -> {
                b.same(network().insert(null, 0, b.key("minecraft:" + name), count, true), count, "items seeded: " + name);
                expected.put(name, (long) count);
            });
            expected.put("emerald", 48L);
            expected.put("name_tag", 5L);
            loaded = true;
            after(WARM_UP, () -> sample("start", this::scheduleStretch));
        });
        h.startSequence().thenExecuteFor(Integer.MAX_VALUE, () -> {
            if (loaded && h.getTick() % 40 == 0) circulate();
        });
    }

    /** Move what the stock card filled back to the import chest, so the cards keep working. */
    private void circulate() {
        Container stock = container(STOCK), in = container(IMPORT);
        for (int slot = 0; slot < stock.getContainerSize(); slot++) {
            ItemStack item = stock.getItem(slot);
            if (item.isEmpty()) continue;
            for (int to = 0; to < in.getContainerSize(); to++) {
                if (!in.getItem(to).isEmpty()) continue;
                ItemStack moved = stock.removeItem(slot, 1);
                in.setItem(to, moved);
                circulated += moved.getCount();
                return;
            }
        }
    }

    private Container container(int x) { return (Container) level.getBlockEntity(Builder.at(x)); }

    private Network network() {
        var tower = (dev.siliconics.computer.TowerCase) level.getBlockEntity(Builder.at(TOWER));
        return b.network(tower.computer());
    }

    private void after(int ticks, Runnable action) { h.startSequence().thenExecuteAfter(ticks, action); }

    private void scheduleStretch() {
        int ticks = Math.min(stretch, remaining);
        remaining -= ticks;
        after(ticks, () -> sample("before restart " + (restarts + 1), this::unload));
    }

    private void force(boolean forced) {
        for (int x = -2; x <= 1; x++) for (int z = -1; z <= 0; z++) level.setChunkForced(x, z, forced);
        if (forced) for (int x = -2; x <= 1; x++) for (int z = -1; z <= 0; z++) level.getChunk(x, z);
    }

    private void unload() {
        loaded = false;
        force(false);
        awaitUnload(UNLOAD_LIMIT);
    }

    private void awaitUnload(int left) {
        var chunks = level.getChunkSource();
        for (int x = -2; x <= 1; x++) for (int z = -1; z <= 0; z++) {
            if (chunks.getChunkNow(x, z) == null) continue;
            b.check(left > 0, "example chunk " + x + ", " + z + " stayed loaded after its ticket was removed");
            after(10, () -> awaitUnload(left - 10));
            return;
        }
        chunks.save(true);
        after(10, this::reload);
    }

    private void reload() {
        b.check(b.networks().loaded().isEmpty() && b.networks().running().isEmpty(), "unloaded devices or networks are still live");
        restart(b);
        force(true);
        loaded = true;
        restarts++;
        after(WARM_UP, () -> sample(remaining == 0 ? "finish" : "after restart " + restarts, () -> {
            if (remaining > 0) scheduleStretch();
            else {
                b.check(circulated > 0, "the stock and import cards moved no items");
                System.out.printf(Locale.UK, "SOAK completed %d restarts and circulated %d items%n", restarts, circulated);
                force(false);
                h.succeed();
            }
        }));
    }

    /** Forget just the network and drive data in the live saved-data cache, then let the usual loader open them. */
    static void restart(Bench b) {
        var server = b.h.getLevel().getServer();
        var files = server.overworld().getDataStorage();
        files.save();
        Networks old = b.networks();
        Storage oldStorage = old.storage();
        Map<?, ?> cache = (Map<?, ?>) read(DimensionDataStorage.class, files, "cache");
        cache.values().removeIf(data -> data == old || data == oldStorage || data != null && data.getClass().getEnclosingClass() == Storage.class);
        try {
            field(Networks.class, "current").set(null, null);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        b.check(b.networks() != old && b.networks().storage() != oldStorage, "the restart reused the live graph or vault");
        b.check(!Saves.halted(server), "the saved data could not be loaded");
    }

    private record Snapshot(Map<String, Long> totals, Map<String, Integer> retained, double ms) {}

    private void sample(String phase, Runnable next) {
        double[] elapsed = {0};
        h.startSequence().thenIdle(1).thenExecuteFor(SAMPLE, () -> elapsed[0] += b.networks().cost()).thenExecute(() -> {
            var seen = new Snapshot(totals(), retained(), elapsed[0] / SAMPLE / 1e6);
            System.out.printf(Locale.UK, "SOAK %s: %s, retained %s, %.4f ms/tick%n", phase, seen.totals, seen.retained, seen.ms);
            h.assertValueEqual(seen.totals, expected, "item totals " + phase);
            if (baseline == null) baseline = seen;
            else {
                seen.retained.forEach((name, size) -> {
                    int start = baseline.retained.get(name);
                    boolean fixed = List.of("networks", "devices", "entries", "runs", "listeners").contains(name);
                    int max = fixed ? start : 2 * start + 16;
                    b.check(size <= max, name + " grew from " + start + " to " + size + " " + phase);
                });
                b.check(seen.ms <= Math.max(0.25, baseline.ms * 3), "tick cost regressed " + phase);
            }
            next.run();
        });
    }

    private Map<String, Long> totals() {
        Map<String, Long> counts = new LinkedHashMap<>();
        network().index().each((key, count) -> counts.merge(label(key), count, Long::sum));
        // The store barrel is a mount and is already counted by the network index.
        for (int x : new int[] {IMPORT, STOCK}) {
            Container c = container(x);
            for (int i = 0; i < c.getContainerSize(); i++) {
                ItemStack item = c.getItem(i);
                if (!item.isEmpty()) counts.merge(label(b.key(item)), (long) item.getCount(), Long::sum);
            }
        }
        return counts;
    }

    private static String label(ResKey key) {
        // One figure for all of them, or a report would be full of recipes.
        if (key.id().equals(RECIPE)) return RECIPE;
        String id = key.id().startsWith("minecraft:") ? key.id().substring("minecraft:".length()) : key.id();
        return key.hasData() ? id + key.data() : id;
    }

    private Map<String, Integer> retained() {
        Networks n = b.networks();
        Keys keys = Keys.in(level.registryAccess());
        return Map.of(
                "networks", n.running().size(), "devices", n.loaded().size(), "entries", n.entries().size(), "runs", n.runs().size(),
                "index keys", n.running().stream().mapToInt(net -> net.index().types()).sum(),
                "listeners", n.running().stream().mapToInt(Network::watchers).sum(),
                "scheduled work", n.running().stream().mapToInt(net -> ((Collection<?>) read(Network.class, net, "queue")).size()).sum(),
                "network caches", n.running().stream().mapToInt(net -> size(Network.class, net, "memos")).sum(),
                "route cache", routeCache(n.graph()),
                "item caches", List.of("plain", "patched", "stacks", "patches").stream().mapToInt(name -> size(Keys.class, keys, name)).sum());
    }

    private static int routeCache(NetGraph graph) {
        Map<?, ?> nodes = (Map<?, ?>) read(NetGraph.class, graph, "nodes");
        var components = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        int routes = 0;
        for (Object node : nodes.values()) {
            Object component = read(node.getClass(), node, "component");
            if (component == null || !components.add(component)) continue;
            Map<?, ?> paths = (Map<?, ?>) read(component.getClass(), component, "paths");
            for (Object byEnd : paths.values()) for (Object byVlan : ((Map<?, ?>) byEnd).values()) routes += ((Map<?, ?>) byVlan).size();
        }
        return routes;
    }

    private static int size(Class<?> type, Object object, String name) { return ((Map<?, ?>) read(type, object, name)).size(); }

    private static Field field(Class<?> type, String name) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Object read(Class<?> type, Object object, String name) {
        try {
            return field(type, name).get(object);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
}
