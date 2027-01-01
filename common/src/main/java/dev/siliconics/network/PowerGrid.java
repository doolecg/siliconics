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
 * The plan of who feeds whom is worked out when something changes and twice a second, and then only applied each tick.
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

    private final Networks networks;
    private List<Group> groups = List.of();
    /** Devices that want power and have nothing to get it from. */
    private List<NetDevice> dark = List.of();
    /** Every device that gets power, which may come from more than one group. */
    private List<NetDevice> lit = List.of();
    private boolean changed = true;

    PowerGrid(Networks networks) { this.networks = networks; }

    void changed() { changed = true; }

    void tick(long now) {
        if (changed || now % 10 == 0) plan();
        for (NetDevice d : dark) d.powered(0);
        for (NetDevice d : lit) d.got = 0;
        for (Group g : groups) {
            double fe = g.watts / WATTS_PER_FE.get();
            long need = (long) Math.ceil(Math.max(0, fe - g.carry)), taken = 0;
            for (NetDevice s : g.sources) {
                if (taken >= need) break;
                EnergyPort port = s.source();
                if (port != null) {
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
        for (NetDevice d : lit) {
            double wanted = d.wants();
            d.power = wanted <= 0 ? 1 : Math.min(1, d.got / wanted);
            d.powered(d.got);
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

    private void plan() {
        changed = false;
        Map<NetDevice, Group> placed = new HashMap<>();
        List<Group> all = new ArrayList<>();
        for (NetDevice d : networks.loaded()) d.power = 0;
        // Everything joined by power cables is one group.
        for (NetDevice start : networks.loaded()) {
            if (placed.containsKey(start) || start.powerPorts() == 0 && start.source() == null) continue;
            Group g = new Group();
            ArrayDeque<NetDevice> todo = new ArrayDeque<>(List.of(start));
            placed.put(start, g);
            while (!todo.isEmpty()) {
                NetDevice d = todo.remove();
                g.members.add(d);
                if (d.source() != null) g.sources.add(d);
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
        // A split keeps the unused fraction with the group of the source that paid for it.
        for (Group old : groups) {
            Group next = placed.get(old.paidBy);
            if (old.carry <= 0 || next == null) continue;
            next.carry += old.carry;
            next.paidBy = old.paidBy;
        }
        all.removeIf(g -> g.carry == 0 && (g.draws.isEmpty() && g.fills.isEmpty() || g.sources.isEmpty()));
        for (Group g : all) {
            g.draws.forEach((d, w) -> {
                g.watts += w;
                if (!d.canWait()) g.first += w;
            });
            for (double w : g.fills.values()) g.filling += w;
        }
        groups = all;
        Set<NetDevice> powered = new LinkedHashSet<>();
        for (Group g : all) { powered.addAll(g.draws.keySet()); powered.addAll(g.fills.keySet()); }
        lit = List.copyOf(powered);
        dark = networks.loaded().stream().filter(d -> d.wants() > 0 && !powered.contains(d)).toList();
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
