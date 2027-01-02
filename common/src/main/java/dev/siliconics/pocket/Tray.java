package dev.siliconics.pocket;

import com.mojang.serialization.Codec;
import dev.siliconics.core.ResAmount;
import dev.siliconics.core.ResKey;
import dev.siliconics.network.GraphCodecs;
import dev.siliconics.platform.ResourcePort;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/** A few kinds of items and fluids on their way between the network and the blocks beside a world port. */
final class Tray implements ResourcePort {
    static final int KINDS = 9, ITEMS = 64, FLUID = 16_000;
    static final Codec<Map<ResKey, Long>> CODEC = GraphCodecs.AMOUNTS;

    private final Map<ResKey, Long> held = new LinkedHashMap<>();
    private final Runnable changed;

    Tray(Runnable changed) { this.changed = changed; }

    boolean isEmpty() { return held.isEmpty(); }
    Map<ResKey, Long> held() { return held; }
    List<ResKey> kinds() { return List.copyOf(held.keySet()); }
    void set(Map<ResKey, Long> to) { held.clear(); held.putAll(to); }

    long room(ResKey key) {
        if (held.size() >= KINDS && !held.containsKey(key)) return 0;
        return Math.max(0, (key.kind() == ResKey.Kind.ITEM ? ITEMS : FLUID) - held.getOrDefault(key, 0L));
    }
    /** Takes in all of it, even where there is no room left, as {@link dev.siliconics.platform.Faces.Intake} asks on commit. */
    void add(ResKey key, long amount) {
        if (amount <= 0) return;
        held.merge(key, amount, Long::sum);
        changed.run();
    }
    /** Takes in all of these or none of them. While it is empty a set may be larger than its room, or one that large would never get through. */
    boolean addAll(List<ResAmount> all) {
        Map<ResKey, Long> sum = new LinkedHashMap<>();
        all.forEach(a -> sum.merge(a.key(), a.amount(), Long::sum));
        long fresh = sum.keySet().stream().filter(k -> !held.containsKey(k)).count();
        if (!held.isEmpty() && (held.size() + fresh > KINDS || sum.entrySet().stream().anyMatch(e -> room(e.getKey()) < e.getValue()))) return false;
        sum.forEach(this::add);
        return true;
    }

    @Override public long insert(ResKey key, long amount, boolean commit) {
        long n = Math.min(amount, room(key));
        if (commit) add(key, n);
        return n;
    }
    @Override public long extract(ResKey key, long amount, boolean commit) {
        long n = Math.min(amount, held.getOrDefault(key, 0L));
        if (n <= 0) return 0;
        if (commit) {
            held.computeIfPresent(key, (k, had) -> had <= n ? null : had - n);
            changed.run();
        }
        return n;
    }
    @Override public long count(ResKey key) { return held.getOrDefault(key, 0L); }
    @Override public void each(BiConsumer<ResKey, Long> seen) { Map.copyOf(held).forEach(seen); }

    @Override public long move(ResourcePort to, Predicate<ResKey> filter, long max) {
        long done = 0;
        for (ResKey key : kinds()) if (done < max && filter.test(key)) done += to.fill(key, max - done, this::extract);
        return done;
    }
    @Override public long take(Predicate<ResKey> filter, long max, Sink to) {
        long done = 0;
        for (ResKey key : kinds()) {
            if (done >= max || !filter.test(key)) continue;
            long can = to.offer(key, extract(key, max - done, false), false);
            if (can > 0) done += to.offer(key, extract(key, can, true), true);
        }
        return done;
    }
    @Override public long fill(ResKey key, long max, Source from) {
        long can = from.draw(key, Math.min(max, room(key)), false);
        if (can <= 0) return 0;
        long got = from.draw(key, can, true);
        add(key, got);
        return got;
    }
    /** It takes every kind, so it is the first port for all of them. */
    @Override public boolean fillAll(List<ResourcePort> items, List<ResourcePort> fluids, List<ResAmount> all) { return addAll(all); }
}
