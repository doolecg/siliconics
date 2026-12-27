package dev.siliconics.core.cable;

import dev.siliconics.core.Cell;
import java.util.*;

public final class Places {
    private static final double[][] POINTS = {
        {8, 8, 8}, {5, 5, 11}, {11, 11, 5}, {5, 11, 8}, {11, 5, 8},
        {5, 8, 5}, {11, 8, 11}, {8, 5, 5}, {8, 11, 11}
    };
    public static final int COUNT = POINTS.length;

    private Places() {}

    /** X coordinate in sixteenths of a block. */
    public static double x(int place) { return POINTS[place][0]; }
    /** Y coordinate in sixteenths of a block. */
    public static double y(int place) { return POINTS[place][1]; }
    /** Z coordinate in sixteenths of a block. */
    public static double z(int place) { return POINTS[place][2]; }
    public static double[] point(int place) { return POINTS[place]; }

    public static int pick(Route route, Occupancy taken) {
        return pick(route, taken, -1);
    }

    public static int pick(Route route, Occupancy taken, int preferred) { return pick(route, taken, preferred, place -> true); }

    /** @param fits says which places the things at the ends of the route can take a plug in */
    public static int pick(Route route, Occupancy taken, int preferred, java.util.function.IntPredicate fits) {
        List<List<Way>> ways = ways(route, taken);
        if (preferred >= 0 && preferred < COUNT && fits.test(preferred) && clear(route, taken, ways, preferred)) return preferred;
        for (int place = 0; place < COUNT; place++) {
            if (place != preferred && fits.test(place) && clear(route, taken, ways, place)) return place;
        }
        return -1;
    }

    private static List<List<Way>> ways(Route route, Occupancy taken) {
        List<List<Way>> ways = new ArrayList<>(route.cells().size());
        for (int i = 0; i < route.cells().size(); i++) ways.add(Curve.ways(route, i, taken::stop));
        return ways;
    }

    private static boolean clear(Route route, Occupancy taken, List<List<Way>> ways, int place) {
        for (int i = 0; i < ways.size(); i++) {
            if (!taken.clear(route.cells().get(i), Curve.cell(place, route.type(), ways.get(i)), route.ends())) return false;
        }
        return true;
    }

    private record Piece(Cell cell, List<Box> boxes) {}
    private record Option(int place, List<Piece> pieces) {}

    /** Finds a joint assignment in input route order. The supplied occupancy is read-only. */
    public static Optional<List<Integer>> settle(List<Route> routes, Occupancy taken, List<Integer> preferred) {
        if (routes.size() != preferred.size()) throw new IllegalArgumentException("Each route needs a preference");
        List<List<Option>> options = new ArrayList<>();
        for (int i = 0; i < routes.size(); i++) {
            Route route = routes.get(i);
            var ways = ways(route, taken);
            List<Option> available = new ArrayList<>();
            int preference = preferred.get(i);
            for (int place = 0; place < COUNT; place++) {
                List<Piece> pieces = new ArrayList<>();
                for (int j = 0; j < ways.size(); j++) {
                    Cell cell = route.cells().get(j);
                    List<Box> boxes = Curve.cell(place, route.type(), ways.get(j));
                    if (!taken.clear(cell, boxes, route.ends())) break;
                    pieces.add(new Piece(cell, boxes));
                }
                if (pieces.size() == ways.size()) {
                    available.add(place == preference ? 0 : available.size(), new Option(place, pieces));
                }
            }
            if (available.isEmpty()) return Optional.empty();
            options.add(available);
        }

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < routes.size(); i++) order.add(i);
        order.sort(Comparator.comparingInt(i -> options.get(i).size()));
        Integer[] chosen = new Integer[routes.size()];
        return assign(options, order, chosen, new Occupancy(), 0)
                ? Optional.of(List.of(chosen)) : Optional.empty();
    }

    private static boolean assign(List<List<Option>> options, List<Integer> order, Integer[] chosen,
                                  Occupancy assigned, int depth) {
        if (depth == order.size()) return true;
        int index = order.get(depth);
        for (Option option : options.get(index)) {
            if (option.pieces().stream().anyMatch(p -> !assigned.clear(p.cell(), p.boxes()))) continue;
            for (Piece piece : option.pieces()) assigned.add(piece.cell(), piece.boxes());
            chosen[index] = option.place();
            if (assign(options, order, chosen, assigned, depth + 1)) return true;
            for (Piece piece : option.pieces()) assigned.remove(piece.cell(), piece.boxes());
        }
        return false;
    }
}
