package dev.siliconics.far;

import dev.siliconics.comms.CommsData;
import dev.siliconics.comms.CommsMap;
import dev.siliconics.computer.Computer;
import dev.siliconics.computer.Part;
import dev.siliconics.core.net.Run;
import dev.siliconics.core.radio.CardTier;
import dev.siliconics.core.radio.Radio;
import dev.siliconics.core.radio.RadioSettings;
import dev.siliconics.core.radio.Weather;
import dev.siliconics.core.sim.PartSpec;
import dev.siliconics.core.sim.PartType;
import dev.siliconics.far.DishEntity.Dish;
import dev.siliconics.mc.GlobalPos;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Positions;
import dev.siliconics.mc.Servers;
import dev.siliconics.mc.Stacks;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.platform.Platform;
import dev.siliconics.world.Milestones;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

/**
 * The slow clock of the radio links. Once a second it gives radio cards to dishes, joins or splits networks as power, cards
 * and weather say, and keeps the chunks of powered relays loaded.
 */
public final class Relays {
    /** Gb between two dishes of one relay, which pass traffic on far faster than any radio link. */
    private static final double HUB_GB = 100_000;
    /** Looks without power before a relay lets its chunk go. After a restart, power takes a moment to arrive. */
    private static final int GRACE = 5;

    private static final Set<Dish> DISHES = new LinkedHashSet<>();
    private static final Map<GlobalPos, Integer> MISSES = new HashMap<>();

    /** A radio card and the computer it is in. */
    private record Card(Computer computer, PartSpec spec) {}
    /** A powered computer with a radio card and a dish, the chunks it wants kept, and its dishes. */
    private record Relay(UUID owner, Set<Long> chunks, List<Dish> dishes) {}

    private Relays() {}

    static void add(Dish dish) { DISHES.add(dish); }

    static void stopping() { DISHES.clear(); MISSES.clear(); }

    static void started(MinecraftServer server) {
        FarData.of(server).relays.forEach((at, claim) -> claim.chunks().forEach(chunk -> load(server, at, chunk, true)));
    }

    /** Whether the relay computer at this place keeps chunks loaded. */
    public static boolean loading(MinecraftServer server, GlobalPos computer) { return FarData.of(server).loads(computer); }

    /** Lets go of the chunks of a relay at once. */
    public static void release(MinecraftServer server, GlobalPos computer) {
        FarData data = FarData.of(server);
        FarData.Claim claim = data.relays.remove(computer);
        MISSES.remove(computer);
        if (claim == null) return;
        data.setDirty();
        claim.chunks().forEach(chunk -> load(server, computer, chunk, false));
    }

    private static void load(MinecraftServer server, GlobalPos owner, long chunk, boolean on) {
        WorldServer level = Servers.getLevel(server, owner.dimension());
        if (level != null) Platform.GET.loadChunk(level, owner.pos(), Positions.chunk(chunk), on);
    }

    static void tick(MinecraftServer server) {
        Networks n = Networks.of(server);
        FarData data = FarData.of(server);
        DISHES.removeIf(d -> n.device(d.id()) != d);
        Map<Long, Card> serving = new HashMap<>();
        Map<GlobalPos, Relay> relays = new LinkedHashMap<>();
        Set<Long> seen = new HashSet<>();
        for (Dish d : DISHES.stream().sorted(Comparator.comparingLong(NetDevice::id)).toList()) {
            if (!seen.contains(d.id())) wire(n, data, d.id(), seen, serving, relays);
        }
        pairs(n, data, serving);
        messageLinks(n, serving);
        keepLoaded(server, data, relays);
        Links.tick(n);
    }

    /** Every device that cables alone lead to. Radio and entangled joins are left out, so each base is looked at by itself. */
    private static Set<Long> cabled(Networks n, long from) {
        Set<Long> seen = new LinkedHashSet<>();
        Deque<Long> next = new ArrayDeque<>();
        seen.add(from);
        next.add(from);
        while (!next.isEmpty()) {
            for (Run r : n.graph().runsOf(next.remove())) {
                if (!r.type().carriesData()) continue;
                List<Long> ends = new ArrayList<>(r.taps());
                ends.add(r.a().device());
                ends.add(r.b().device());
                for (long id : ends) if (seen.add(id)) next.add(id);
            }
        }
        return seen;
    }

    private static List<PartSpec> radios(Computer c) { return c.parts(PartType.RADIO); }

    /** Hands the radio cards of one cabled base to its paired dishes. */
    private static void wire(Networks n, FarData data, long from, Set<Long> seen, Map<Long, Card> serving, Map<GlobalPos, Relay> relays) {
        List<Dish> dishes = new ArrayList<>();
        List<Computer> computers = new ArrayList<>();
        cabled(n, from).stream().sorted().forEach(id -> {
            seen.add(id);
            if (n.device(id) instanceof Dish d) dishes.add(d);
            else if (n.device(id) instanceof Computer c) computers.add(c);
        });
        List<Card> cards = new ArrayList<>();
        for (Computer c : computers) if (c.on()) for (PartSpec spec : radios(c)) cards.add(new Card(c, spec));
        cards.sort(Comparator.comparingDouble((Card c) -> c.spec().stat("range")).reversed());
        boolean fitted = computers.stream().anyMatch(c -> !radios(c).isEmpty());
        int used = 0;
        Dish first = null;
        long hub = 0;
        for (Dish dish : dishes) {
            dish.status = computers.isEmpty() ? Dish.Status.NOT_WIRED : !fitted ? Dish.Status.NO_CARD : cards.isEmpty() ? Dish.Status.NO_POWER : Dish.Status.UNPAIRED;
            dish.mbps = 0;
            dish.limited = false;
            FarData.Pair pair = data.dishes.get(dish.id());
            boolean messages = MessageLinks.partner(n.server(), dish.id()) != 0, served = (pair != null || messages) && used < cards.size();
            if (served) {
                Card card = cards.get(used++);
                serving.put(dish.id(), card);
                CommsMap.served(n, dish.id(), new CommsData.Served(card.spec().stat("range"), card.computer().id(), hub));
                if (hub == 0) hub = dish.id();
            } else {
                CommsMap.unserved(n, dish.id(), pair == null && !messages || takenAway(n, dish.id(), computers));
                if ((pair != null || messages) && !cards.isEmpty()) dish.status = Dish.Status.NO_SPARE_CARD;
            }
            // A link for messages alone joins no networks.
            if (pair == null) continue;
            // The dishes of one base are joined straight to each other, because traffic does not pass through a computer.
            if (served && first != null) Bridges.join(n, pair.hub(), dish, first, HUB_GB);
            else Bridges.cut(n, pair.hub());
            if (served && first == null) first = dish;
        }
        if (dishes.isEmpty()) return;
        for (Computer c : computers) {
            if (!c.on() || radios(c).isEmpty()) continue;
            Networks.Entry entry = n.entry(c.id());
            Relay relay = relays.computeIfAbsent(GlobalPos.of(Levels.dimension(c.level()), c.pos()),
                    at -> new Relay(entry.owner(), new HashSet<>(Set.of(Positions.chunkLong(at.pos()))), new ArrayList<>()));
            relay.dishes().addAll(dishes);
            // The dish may stand in the next chunk, and the link needs it as much as the computer.
            for (Dish d : dishes) {
                Card card = serving.get(d.id());
                if (card != null && card.computer() == c) relay.chunks().add(Positions.chunkLong(d.pos()));
            }
        }
    }

    /** Whether a dish lost its card because a player switched off, emptied or unplugged the computer that had it. */
    private static boolean takenAway(Networks n, long dish, List<Computer> cabled) {
        CommsData.Served by = CommsData.of(n.server()).served(dish);
        if (by == null || n.entry(by.computer()) == null) return true;
        return n.device(by.computer()) instanceof Computer c && (!c.switched() || radios(c).isEmpty() || !cabled.contains(c));
    }

    /** The lamp and the screen of dishes whose link is for messages only. They do not turn, because that would show where the other one stands. */
    private static void messageLinks(Networks n, Map<Long, Card> serving) {
        for (CommsData.MessageLink l : CommsData.of(n.server()).links()) {
            for (long id : new long[] {l.a(), l.b()}) {
                if (!l.radio() || !(n.device(id) instanceof Dish d)) continue;
                if (serving.containsKey(id)) d.status = CommsMap.joined(n, id, l.other(id)) ? Dish.Status.LINKED : Dish.Status.PARTNER_NOT_READY;
                d.show(d.turn());
            }
        }
    }

    private static void pairs(Networks n, FarData data, Map<Long, Card> serving) {
        for (Dish d : List.copyOf(DISHES)) {
            FarData.Pair pair = data.dishes.get(d.id());
            if (pair != null && n.entry(pair.partner()) == null) { Dishes.drop(n, d.id()); pair = null; }
            if (pair == null) continue;
            Dish other = n.device(pair.partner()) instanceof Dish o ? o : null;
            // Two loaded ends are dealt with once, from the older one.
            if (other != null && other.id() < d.id()) continue;
            long mbps = 0;
            boolean here = serving.containsKey(d.id()), there = other != null && serving.containsKey(other.id());
            if (other == null) { if (here) d.status = Dish.Status.PARTNER_AWAY; }
            else if (here && there) {
                mbps = mbps(d, serving.get(d.id()).spec(), other, serving.get(other.id()).spec());
                d.status = other.status = mbps > 0 ? Dish.Status.LINKED : Dish.Status.OUT_OF_RANGE;
            } else if (here) d.status = Dish.Status.PARTNER_NOT_READY;
            else if (there) other.status = Dish.Status.PARTNER_NOT_READY;
            if (mbps > 0 && d.mbps == 0) Milestones.reached(n.server(), n.entry(d.id()).owner(), Milestones.RELAY);
            if (mbps > 0) Bridges.join(n, pair.bridge(), d, other, mbps / 1_000.0);
            else Bridges.cut(n, pair.bridge());
            d.mbps = mbps;
            if (other != null) other.mbps = mbps;
        }
        // Lamps last, when both ends of every link have their answer.
        for (Dish d : DISHES) {
            FarData.Pair pair = data.dishes.get(d.id());
            if (pair == null) d.show(d.turn());
            else turn(d, n.entry(pair.partner()).pos());
        }
    }

    private static void turn(Dish d, GlobalPos towards) {
        double east = towards.pos().getX() - d.pos().getX(), north = d.pos().getZ() - towards.pos().getZ();
        d.show(Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(east, north)) / 22.5), 16));
    }

    private static long mbps(Dish a, PartSpec one, Dish b, PartSpec two) {
        double range = Math.min(one.stat("range"), two.stat("range"));
        long full = Math.round(Math.min(one.stat("link"), two.stat("link")) * 1_000);
        RadioSettings settings = new RadioSettings(range, full, range, full, Far.RAIN.get(), Far.THUNDER.get(), Far.RELAYS.get());
        return Radio.mbps(CardTier.BASIC, Math.sqrt(a.pos().distanceSq(b.pos())), weather(a), weather(b), settings);
    }

    static Weather weather(Dish d) {
        WorldServer level = d.level();
        return Weather.at(level.isRaining(), level.isThundering(), !(level.getBiome(d.pos()).canRain() || level.getBiome(d.pos()).getEnableSnow()));
    }

    /** How far the dish can be paired, in blocks: the best card wired to it, or the best card there is while none is. */
    static double reach(Networks n, long dish) {
        double best = cabled(n, dish).stream().map(n::device).filter(d -> d instanceof Computer)
                .flatMap(d -> radios((Computer) d).stream()).mapToDouble(p -> p.stat("range")).max().orElse(0);
        if (best > 0) return best;
        var registries = Servers.registryAccess(n.server());
        return List.of(Far.RADIO_BASIC, Far.RADIO_ADVANCED).stream().map(item -> Part.of(registries, Stacks.of(item.get())))
                .mapToDouble(p -> p == null ? 0 : p.stat("range")).max().orElse(0);
    }

    private static void keepLoaded(MinecraftServer server, FarData data, Map<GlobalPos, Relay> relays) {
        for (var e : relays.entrySet()) {
            GlobalPos at = e.getKey();
            Relay relay = e.getValue();
            MISSES.remove(at);
            FarData.Claim claim = data.relays.get(at);
            if (claim == null) {
                int has = (int) data.relays.values().stream().filter(c -> c.owner().equals(relay.owner())).count();
                RadioSettings settings = new RadioSettings(0, 0, 0, 0, 0, 0, Far.RELAYS.get());
                if (!Radio.mayLoadRelay(has, settings)) {
                    relay.dishes().forEach(d -> d.limited = true);
                    continue;
                }
                claim = new FarData.Claim(relay.owner(), new HashSet<>());
                data.relays.put(at, claim);
            }
            if (claim.chunks().equals(relay.chunks())) continue;
            for (long chunk : relay.chunks()) if (!claim.chunks().contains(chunk)) load(server, at, chunk, true);
            for (long chunk : claim.chunks()) if (!relay.chunks().contains(chunk)) load(server, at, chunk, false);
            claim.chunks().clear();
            claim.chunks().addAll(relay.chunks());
            data.setDirty();
        }
        for (GlobalPos at : List.copyOf(data.relays.keySet())) {
            if (!relays.containsKey(at) && MISSES.merge(at, 1, Integer::sum) >= GRACE) release(server, at);
        }
    }
}
