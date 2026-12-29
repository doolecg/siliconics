package dev.siliconics.security;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Saves;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ComponentSerialization;
import dev.siliconics.mc.DimensionDataStorage;
import dev.siliconics.mc.GameCodecs;
import dev.siliconics.mc.Servers;
import dev.siliconics.network.GraphCodecs;
import dev.siliconics.network.Networks;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;

/**
 * The security log of each network and the wait after a slowdown, saved with the world. A log is kept for the devices
 * that were joined when it was written, so it stays with a network however it is cut or grows.
 */
public final class SecurityData extends Saves.Data {
    /** Events kept for each network. */
    public static final int KEPT = 50;

    /** @param id counts up, so that events come back in order and once each @param time in game ticks */
    public record Event(long id, long time, Component line, BlockPos pos) {
        static final Codec<Event> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("id").forGetter(Event::id), Codec.LONG.fieldOf("time").forGetter(Event::time),
                ComponentSerialization.CODEC.fieldOf("line").forGetter(Event::line), GameCodecs.BLOCK_POS.fieldOf("pos").forGetter(Event::pos)).apply(i, Event::new));
    }

    private record Log(Set<Long> members, List<Event> events) {
        static final Codec<Log> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.listOf().fieldOf("members").forGetter(l -> List.copyOf(l.members)), Saves.list(Event.CODEC).fieldOf("events").forGetter(Log::events)
        ).apply(i, (members, events) -> new Log(new HashSet<>(members), new ArrayList<>(events))));
    }

    private final List<Log> logs = new ArrayList<>();
    /** The tick from which a network may be slowed again, under each device that was in it. */
    private final Map<Long, Long> slowReady = new HashMap<>();
    private long next = 1;

    private static final Codec<SecurityData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("next").forGetter((SecurityData d) -> d.next), Saves.list(Log.CODEC).fieldOf("logs").forGetter((SecurityData d) -> d.logs),
            Codec.unboundedMap(GraphCodecs.ID, Codec.LONG).fieldOf("slow_ready").forGetter((SecurityData d) -> d.slowReady)
    ).apply(i, (next, logs, ready) -> {
        SecurityData d = new SecurityData();
        d.next = next;
        d.logs.addAll(logs);
        d.slowReady.putAll(ready);
        return d;
    }));
    private static final Saves.File<SecurityData> FILE = Saves.file("security", SecurityData::new, CODEC).aside();

    public static SecurityData of(MinecraftServer server) { return FILE.of(server); }
    public static SecurityData of(DimensionDataStorage files) { return FILE.of(files, null); }

    /** The events of the network this device is in, oldest first. */
    public List<Event> log(Networks n, long device) {
        if (n.graph().device(device) == null) return List.of();
        return merged(n.graph().networkOf(device));
    }

    private List<Event> merged(Set<Long> network) {
        // By id, so that halves that are joined again do not show their shared past twice.
        Map<Long, Event> found = new TreeMap<>();
        for (Log log : logs) if (!Collections.disjoint(log.members, network)) log.events.forEach(e -> found.put(e.id, e));
        List<Event> out = new ArrayList<>(found.values());
        return out.subList(Math.max(0, out.size() - KEPT), out.size());
    }

    void record(Networks n, long device, Component line, BlockPos pos) {
        if (n.graph().device(device) == null) return;
        Set<Long> network = n.graph().networkOf(device);
        List<Event> events = new ArrayList<>(merged(network));
        events.add(new Event(next++, Servers.overworld(n.server()).getTotalWorldTime(), line, pos));
        if (events.size() > KEPT) events.removeFirst();
        // These devices now have their log here. Any that are no longer joined to them keep the old one.
        for (Log log : logs) log.members.removeAll(network);
        logs.removeIf(log -> log.members.stream().noneMatch(member -> n.entry(member) != null));
        logs.add(new Log(new HashSet<>(network), events));
        setDirty();
    }

    long slowReadyAt(Networks n, long device) {
        if (n.graph().device(device) == null) return 0;
        return n.graph().networkOf(device).stream().mapToLong(member -> slowReady.getOrDefault(member, 0L)).max().orElse(0);
    }

    void slowReady(Networks n, long device, long at) {
        if (n.graph().device(device) == null) return;
        for (long member : n.graph().networkOf(device)) slowReady.put(member, at);
        setDirty();
    }
}
