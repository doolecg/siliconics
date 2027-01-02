package dev.siliconics.network;

import dev.siliconics.core.Maths;
import dev.siliconics.Config;
import dev.siliconics.core.net.PortRef;
import dev.siliconics.core.net.Run;
import dev.siliconics.platform.EnergyPort;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Shares out energy. Power cables carry any amount. Copper data runs carry a little, enough for small devices.
 * The plan of who feeds whom is worked out when something changes, which is looked for about three times a second, and then only applied each tick.
 */
public final class PowerGrid {
    public static final Config.Option<Double> COPPER_WATTS = Config.number("power.copperWatts", 60.0, 0, 100_000, "Watts one copper data run can carry.");
    public static final Config.Option<Double> WATTS_PER_FE = Config.number("power.wattsPerFe", 10.0, 0.01, 10_000, "Watts given by 1 FE per tick.");

    private static final class Group {
        /** Everything joined by power cables, in the order it was found. */
        final List<NetDevice> members = new ArrayList<>();
        final List<NetDevice> sources = new ArrayList<>();
        /** Watts each device may draw, after the limits of copper runs. */
        final Map<NetDevice, Double> draws = new LinkedHashMap<>();
        /** The same for batteries, which get only what other sources have left over. */
        final Map<NetDevice, Double> fills = new LinkedHashMap<>();
        double watts, filling;
        /** The part of the watts that goes to devices that cannot wait. */
        double first;
        /** Part of an FE that was taken from a source but not yet used. */
        double carry;
        NetDevice paidBy;
    }
    private record Step(NetDevice device, List<Integer> runs) {}

    /** Devices that any kind of cable or link joins. Nothing outside can change who feeds whom in here, so each has a plan of its own. */
    private static final class Island {
        /** In the order the networks list them. */
        final List<NetDevice> devices = new ArrayList<>();
        /** What each of them said of itself when the plan was made. */
        List<Said> said = List.of();
        List<Group> groups = List.of();
        /** Devices that want power and have nothing to get it from. */
        List<NetDevice> dark = List.of();
        /** Every device that gets power, which may come from more than one group. */
        List<NetDevice> lit = List.of();

    }
    /** All that a plan goes by, beside the cables. */
    private record Said(double wants, double boost, boolean source, int order, int ports, boolean waits, boolean stores, boolean passes, boolean fed, List<NetDevice> links) {
        static Said of(NetDevice d, boolean source) {
            return new Said(d.wants(), d.copperBoost(), source, d.sourceOrder(), d.powerPorts(), d.canWait(), d.stores(), d.passesPower(), d.copperFed(), d.powerLinks());
        }
    }

    /** An odd number, so that a supply that gives every other tick is not found empty each time. */
    private static final int LOOK_EVERY = 7;
    /** Ticks for which a supply that has run empty still counts as one. Some are filled only now and then. */
    private static final int KEEP = 10;

    private final Networks networks;
    private List<Island> islands = List.of();
    private boolean changed = true;
    /** What a copper run carried when the plans were made. The setting can change while the game runs. */
    private double copper;
    private long now;

    PowerGrid(Networks networks) { this.networks = networks; }

    void changed() { changed = true; }
    /** How often it was planned who feeds this device. At rest that stands still. */
    public int plans(NetDevice d) { return d.plans; }

    void tick(long now) {
        this.now = now;
        if (copper != COPPER_WATTS.get()) changed = true;
        // Not all in the same tick, so that a server with many bases has no longer one twice a second.
        for (int i = (int) (now % LOOK_EVERY); i < islands.size() && !changed; i += LOOK_EVERY) look(islands.get(i));
        if (changed) planAll();
        for (Island i : islands) for (NetDevice d : i.dark) d.powered(0);
        for (Island i : islands) for (NetDevice d : i.lit) d.got = 0;
        for (Island i : islands) for (Group g : i.groups) share(g);
        for (Island i : islands) for (NetDevice d : i.lit) {
            double wanted = d.wants();
            d.power = wanted <= 0 ? 1 : Math.min(1, d.got / wanted);
            d.powered(d.got);
        }
    }

    private void share(Group g) {
        double fe = g.watts / WATTS_PER_FE.get();
        long need = (long) Math.ceil(Math.max(0, fe - g.carry)), taken = 0;
        for (NetDevice s : g.sources) {
            if (taken >= need) break;
            EnergyPort port = s.source();
            if (port != null) {
                s.gave = now;
                long paid = port.extract(need - taken, true);
                if (paid > 0) g.paidBy = s;
                taken += paid;
            }
        }
        double have = taken + g.carry, first = g.first / WATTS_PER_FE.get(), later = fe - first;
        double share = first <= 0 ? 1 : Math.min(1, have / first), rest = later <= 0 ? 0 : Maths.clamp((have - first) / later, 0, 1);
        g.carry = Math.max(0, have - fe);
        for (var draw : g.draws.entrySet()) draw.getKey().got += draw.getValue() * (draw.getKey().canWait() ? rest : share);
        if (g.filling > 0) fill(g);
    }

    private List<Said> ask(Island i) {
        List<Said> out = new ArrayList<>(i.devices.size());
        for (NetDevice d : i.devices) out.add(Said.of(d, gives(d)));
        return out;
    }

    private boolean gives(NetDevice d) {
        if (d.source() != null) d.gave = now;
        return now - d.gave <= KEEP;
    }

    /** Plans for an island again if one of its devices says something else than it did. */
    private void look(Island i) {
        List<Said> says = ask(i);
        if (says.equals(i.said)) return;
        // A new link may lead to another island.
        for (int d = 0; d < says.size(); d++) if (!says.get(d).links.equals(i.said.get(d).links)) { changed = true; return; }
        plan(List.of(i), i.groups);
    }

    private void planAll() {
        changed = false;
        copper = COPPER_WATTS.get();
        List<Group> before = new ArrayList<>();
        for (Island i : islands) before.addAll(i.groups);
        Map<NetDevice, Island> on = new HashMap<>();
        List<Island> all = new ArrayList<>();
        for (NetDevice start : networks.loaded()) {
            if (on.containsKey(start)) continue;
            Island made = new Island();
            all.add(made);
            ArrayDeque<NetDevice> todo = new ArrayDeque<>(List.of(start));
            on.put(start, made);
            while (!todo.isEmpty()) {
                NetDevice d = todo.remove();
                for (NetDevice o : d.powerLinks()) if (on.putIfAbsent(o, made) == null) todo.add(o);
                for (Run r : networks.graph().runsOf(d.id())) for (NetDevice o : ends(r)) if (on.putIfAbsent(o, made) == null) todo.add(o);
            }
        }
        for (NetDevice d : networks.loaded()) on.get(d).devices.add(d);
        islands = all;
        plan(all, before);
    }

    private void plan(List<Island> these, List<Group> before) {
        Map<NetDevice, Group> placed = new HashMap<>();
        for (Island i : these) {
            i.said = ask(i);
            for (NetDevice d : i.devices) d.plans++;
            i.groups = groups(i.devices, placed);
        }
        // A split keeps the unused fraction with the group of the source that paid for it.
        for (Group old : before) {
            Group next = placed.get(old.paidBy);
            if (old.carry <= 0 || next == null) continue;
            next.carry += old.carry;
            next.paidBy = old.paidBy;
        }
        for (Island i : these) {
            i.groups.removeIf(g -> g.carry == 0 && (g.draws.isEmpty() && g.fills.isEmpty() || g.sources.isEmpty()));
            Set<NetDevice> powered = new LinkedHashSet<>();
            for (Group g : i.groups) {
                g.draws.forEach((d, w) -> {
                    g.watts += w;
                    if (!d.canWait()) g.first += w;
                });
                for (double w : g.fills.values()) g.filling += w;
                powered.addAll(g.draws.keySet());
                powered.addAll(g.fills.keySet());
            }
            i.lit = List.copyOf(powered);
            i.dark = i.devices.stream().filter(d -> d.wants() > 0 && !powered.contains(d)).toList();
        }
    }

    private void fill(Group g) {
        // Something else may have filled a battery since the plan was made. What it has no room for stays in the sources.
        Map<NetDevice, Double> wanted = new LinkedHashMap<>();
        double filling = 0;
        for (var fill : g.fills.entrySet()) {
            double now = Math.min(fill.getValue(), fill.getKey().wants());
            wanted.put(fill.getKey(), now);
            filling += now;
        }
        if (filling <= 0) return;
        long room = (long) Math.ceil(filling / WATTS_PER_FE.get()), spare = 0;
        for (NetDevice s : g.sources) {
            if (spare >= room) break;
            EnergyPort port = s.stores() ? null : s.source();
            if (port != null) spare += port.extract(room - spare, true);
        }
        double share = spare * WATTS_PER_FE.get() / filling;
        for (var fill : wanted.entrySet()) fill.getKey().got += fill.getValue() * share;
    }

    /** Who feeds whom among the devices of an island. */
    private List<Group> groups(List<NetDevice> devices, Map<NetDevice, Group> placed) {
        List<Group> all = new ArrayList<>();
        for (NetDevice d : devices) d.power = 0;
        // Everything joined by power cables is one group.
        for (NetDevice start : devices) {
            if (placed.containsKey(start) || start.powerPorts() == 0 && !gives(start)) continue;
            Group g = new Group();
            ArrayDeque<NetDevice> todo = new ArrayDeque<>(List.of(start));
            placed.put(start, g);
            while (!todo.isEmpty()) {
                NetDevice d = todo.remove();
                g.members.add(d);
                if (gives(d)) g.sources.add(d);
                if (d.wants() > 0) (d.stores() ? g.fills : g.draws).put(d, d.wants());
                for (NetDevice o : d.powerLinks()) if (placed.putIfAbsent(o, g) == null) todo.add(o);
                for (Run r : networks.graph().runsOf(d.id())) {
                    if (!r.type().carriesData()) for (NetDevice o : ends(r)) if (placed.putIfAbsent(o, g) == null) todo.add(o);
                }
            }
            g.sources.sort(Comparator.comparingInt(NetDevice::sourceOrder));
            all.add(g);
        }
        // Copper runs then carry a little further from everything that has power, nearest first.
        Map<Integer, Double> left = new HashMap<>();
        Set<NetDevice> fed = new HashSet<>();
        /* Watts each device has been given so far. */
        Map<NetDevice, Double> given = new HashMap<>();
        for (Group g : all) if (!g.sources.isEmpty()) for (NetDevice d : g.members) {
            // An injector still passes on what reaches it over copper, so it is walked through like any other.
            if (d.copperBoost() <= 0) fed.add(d);
            given.put(d, d.wants());
        }
        for (Group g : all) {
            if (g.sources.isEmpty()) continue;
            ArrayDeque<Step> todo = new ArrayDeque<>();
            for (NetDevice d : g.members) if (d.passesPower() && d.copperBoost() <= 0) todo.add(new Step(d, List.of()));
            while (!todo.isEmpty()) {
                Step s = todo.remove();
                for (Run r : networks.graph().runsOf(s.device.id())) {
                    if (!r.type().carriesData() || !r.type().carriesPower) continue;
                    List<Integer> way = new ArrayList<>(s.runs);
                    way.add(r.id());
                    for (NetDevice d : ends(r)) {
                        if (!d.copperFed() || !fed.add(d)) continue;
                        double can = d.wants() - given.getOrDefault(d, 0.0);
                        for (int run : way) can = Math.min(can, left.getOrDefault(run, COPPER_WATTS.get()));
                        if (can > 0) {
                            for (int run : way) left.put(run, left.getOrDefault(run, COPPER_WATTS.get()) - can);
                            g.draws.merge(d, can, Double::sum);
                            given.merge(d, can, Double::sum);
                        }
                        if (d.passesPower()) todo.add(new Step(d, way));
                    }
                }
            }
        }
        // Injectors then add, from their own supply, what the runs could not carry.
        for (Group g : all) {
            if (g.sources.isEmpty()) continue;
            for (NetDevice injector : g.members) if (injector.copperBoost() > 0) boost(g, injector, given);
        }
        return all;
    }

    private void boost(Group g, NetDevice injector, Map<NetDevice, Double> given) {
        double budget = injector.copperBoost();
        Set<NetDevice> seen = new HashSet<>(Set.of(injector));
        ArrayDeque<NetDevice> todo = new ArrayDeque<>(List.of(injector));
        while (!todo.isEmpty()) {
            for (Run r : networks.graph().runsOf(todo.remove().id())) {
                if (!r.type().carriesData() || !r.type().carriesPower) continue;
                for (NetDevice d : ends(r)) {
                    if (!seen.add(d)) continue;
                    double can = Math.min(budget, d.wants() - given.getOrDefault(d, 0.0));
                    if (can > 0) {
                        budget -= can;
                        g.draws.merge(d, can, Double::sum);
                        given.merge(d, can, Double::sum);
                    }
                    if (d.passesPower()) todo.add(d);
                }
            }
        }
    }

    private List<NetDevice> ends(Run r) {
        List<NetDevice> out = new ArrayList<>();
        for (PortRef p : List.of(r.a(), r.b())) { NetDevice d = networks.device(p.device()); if (d != null) out.add(d); }
        for (long tap : r.taps()) { NetDevice d = networks.device(tap); if (d != null) out.add(d); }
        return out;
    }
}
