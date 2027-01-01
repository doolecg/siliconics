package dev.siliconics.comms;

import dev.siliconics.core.Seq;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.Saves;
import dev.siliconics.core.comms.Refusal;
import dev.siliconics.far.Joins;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.jspecify.annotations.Nullable;

/**
 * What messages between computers need to know about blocks that may not be loaded, and what players and operators agreed on.
 * The cabling is not here, because {@link dev.siliconics.network.Networks} saves all of it.
 */
public final class CommsData extends Saves.Data {
    /**
     * A dish that a radio card last served.
     *
     * @param computer the one that holds the card
     * @param hub the dish through which this one passes messages on to the others of its base, or 0
     */
    public record Served(double range, long computer, long hub) {}
    /** Two dishes, or two entangled links, that pass on messages and nothing else. */
    public record MessageLink(int id, boolean radio, long a, long b) {
        public boolean has(long device) { return a == device || b == device; }
        public long other(long device) { return a == device ? b : a; }
    }
    /**
     * Somebody asks for such a link.
     *
     * @param to 0 if nobody will see it, which the one who asks is not told
     * @param address the one that was asked for
     * @param since in milliseconds, by the clock on the wall
     */
    public record Request(int id, boolean radio, long from, long to, String address, UUID player, long since) {}
    /** Words of the operators, for every inbox. */
    public record Announcement(long id, long time, String text) {}

    /** What can get worse without anybody meaning it to. */
    enum Kind { POWER, RADIO, QUBITS }
    record Doubt(Kind kind, long device) {}
    record Route(long from, long to) {}
    /** Mail that the owner of a computer was not told about yet, and the tick before which nothing is said. */
    static final class News { int count; long next; }

    private static final int KEPT = 20;

    private record SavedDish(long dish, Served served) {}
    private record Saved(Set<Long> on, List<SavedDish> dishes, Set<Long> qubits, List<MessageLink> links, List<Request> requests, List<Announcement> announcements, Map<UUID, Long> muted) {}

    private static final Codec<Set<Long>> IDS = Codec.LONG_STREAM.xmap(s -> s.boxed().collect(Collectors.toSet()), s -> s.stream().mapToLong(Long::longValue).sorted());
    private static final Codec<SavedDish> DISH = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("dish").forGetter(SavedDish::dish),
            Codec.DOUBLE.fieldOf("range").forGetter(d -> d.served.range), Codec.LONG.fieldOf("computer").forGetter(d -> d.served.computer),
            Codec.LONG.optionalFieldOf("hub", 0L).forGetter(d -> d.served.hub)).apply(i, (dish, range, computer, hub) -> new SavedDish(dish, new Served(range, computer, hub))));
    private static final Codec<MessageLink> LINK = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(MessageLink::id), Codec.BOOL.fieldOf("radio").forGetter(MessageLink::radio),
            Codec.LONG.fieldOf("a").forGetter(MessageLink::a), Codec.LONG.fieldOf("b").forGetter(MessageLink::b)).apply(i, MessageLink::new));
    private static final Codec<Request> REQUEST = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("id").forGetter(Request::id), Codec.BOOL.fieldOf("radio").forGetter(Request::radio),
            Codec.LONG.fieldOf("from").forGetter(Request::from), Codec.LONG.fieldOf("to").forGetter(Request::to), Codec.STRING.optionalFieldOf("address", "").forGetter(Request::address),
            UUIDUtil.CODEC.fieldOf("player").forGetter(Request::player), Codec.LONG.fieldOf("since").forGetter(Request::since)).apply(i, Request::new));
    private static final Codec<Announcement> ANNOUNCEMENT = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("id").forGetter(Announcement::id),
            Codec.LONG.fieldOf("time").forGetter(Announcement::time), Codec.STRING.fieldOf("text").forGetter(Announcement::text)).apply(i, Announcement::new));
    private static final Codec<CommsData> CODEC = RecordCodecBuilder.<Saved>create(i -> i.group(
            IDS.optionalFieldOf("on", Set.of()).forGetter(Saved::on), Saves.list(DISH).optionalFieldOf("dishes", List.of()).forGetter(Saved::dishes),
            IDS.optionalFieldOf("qubits", Set.of()).forGetter(Saved::qubits), Saves.list(LINK).optionalFieldOf("links", List.of()).forGetter(Saved::links),
            Saves.list(REQUEST).optionalFieldOf("requests", List.of()).forGetter(Saved::requests), Saves.list(ANNOUNCEMENT).optionalFieldOf("announcements", List.of()).forGetter(Saved::announcements),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("muted", Map.of()).forGetter(Saved::muted)).apply(i, Saved::new)).xmap(CommsData::new, CommsData::toSave);
    /** Without this file messages find no way until the bases have been seen again, but nothing else rests on it. */
    private static final Saves.File<CommsData> FILE = Saves.file("comms", CommsData::new, CODEC).aside();

    /** Devices that were on when last seen: computers, and everything that passes messages on. */
    final Set<Long> on = new HashSet<>();
    final Map<Long, Served> dishes = new HashMap<>();
    /** Entangled links whose network had qubits when last seen. */
    final Set<Long> qubits = new HashSet<>();
    private final List<MessageLink> links = new ArrayList<>();
    private final List<Request> requests = new ArrayList<>();
    private final List<Announcement> announcements = new ArrayList<>();
    final Map<UUID, Long> muted = new HashMap<>();

    /** Changes for the worse that are not believed yet, with the tick each began. */
    final Map<Doubt, Long> doubts = new HashMap<>();
    final Map<UUID, News> news = new HashMap<>();
    /** The answers of the route search, as long as nothing they rest on changes. Null for a route. */
    final Map<Route, @Nullable Refusal> routes = new HashMap<>();
    /** Counts up with every change to the map. */
    long version;
    /** What the joins of dishes and links were worked out from, and what came of it. */
    CommsMap.@Nullable Seen seen;
    @Nullable Joins joins;

    private CommsData() {}
    private CommsData(Saved s) {
        on.addAll(s.on);
        s.dishes.forEach(d -> dishes.put(d.dish, d.served));
        qubits.addAll(s.qubits);
        links.addAll(s.links);
        requests.addAll(s.requests);
        announcements.addAll(s.announcements);
        muted.putAll(s.muted);
    }
    private Saved toSave() {
        return new Saved(on, dishes.entrySet().stream().map(e -> new SavedDish(e.getKey(), e.getValue())).toList(), qubits, List.copyOf(links), List.copyOf(requests), List.copyOf(announcements), Map.copyOf(muted));
    }

    public static CommsData of(MinecraftServer server) { return FILE.of(server); }
    public static CommsData of(DimensionDataStorage files) { return FILE.of(files, null); }

    /** Something that a route may rest on is different. */
    public void changed() {
        version++;
        setDirty();
    }

    public @Nullable Served served(long dish) { return dishes.get(dish); }
    public Map<Long, Served> served() { return dishes; }
    public boolean lit(long link) { return qubits.contains(link); }

    // ------------------------------------------------------------------ message-only links
    public List<MessageLink> links() { return links; }
    public @Nullable MessageLink link(long device) {
        for (MessageLink l : links) if (l.has(device)) return l;
        return null;
    }
    public void add(MessageLink link) { links.add(link); changed(); }
    public void remove(MessageLink link) { if (links.remove(link)) changed(); }

    /** The open requests, without those that ran out. */
    public List<Request> requests(long now, long lasts) {
        if (requests.removeIf(r -> now - r.since >= lasts)) setDirty();
        return requests;
    }
    public void add(Request request) { requests.add(request); setDirty(); }
    public void removeRequests(java.util.function.Predicate<Request> which) { if (requests.removeIf(which)) setDirty(); }

    // ------------------------------------------------------------------ operators
    public List<Announcement> announcements() { return announcements; }
    public void announce(long time, String text) {
        announcements.add(new Announcement(announcements.isEmpty() ? 1 : Seq.last(announcements).id + 1, time, text));
        if (announcements.size() > KEPT) announcements.remove(0);
        setDirty();
    }
}
