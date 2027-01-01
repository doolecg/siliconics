package dev.siliconics.core.cable;

import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

public final class RouteFinder {
    private static final int VISIT_LIMIT = 20_000;
    /** An end with no more free blocks around it than this is known to be shut in without a full search. */
    private static final int POCKET = 4_000;
    private static final int BUNDLE = 2, SURFACE = 10, AIR = 12, TURN = 1;
    /**
     * How much each remaining block is taken to cost. The first is never too much, which gives the best route.
     * A long way can need too many visits for that, so the later ones head more directly for the end.
     */
    private static final int[] ESTIMATES = {BUNDLE, 6, AIR};

    /** What is known of a block: what a cable pays to enter it, 0 if it cannot, and the best ways there by the side they came in from. */
    private static final class Place {
        final Cell cell;
        final int cost;
        final Map<Side, List<Step>> ways = new EnumMap<>(Side.class);
        Place(Cell cell, int cost) { this.cell = cell; this.cost = cost; }
    }
    /** @param arrival the way it was going when it came in, or null at the start */
    private record Step(Place place, Side arrival, Step previous, int cells, int cost, long total, int order) {}

    private static final Comparator<Step> PRIORITY = Comparator.comparingLong(Step::total).thenComparingInt(Step::order);

    private RouteFinder() {}

    /** Finds a route using at most maxCells blocks, including both endpoints. */
    public static Optional<List<Cell>> find(Cell from, Cell to, int maxCells, Predicate<Cell> canPass,
                                            Predicate<Cell> hasBundle, Predicate<Cell> touchesSurface) {
        if (distance(from, to) >= maxCells || !canPass.test(from) || !canPass.test(to) || shutIn(to, from, canPass)) return Optional.empty();
        // The same blocks come up many times, from every side and with each estimate. Asking about one reads the blocks around it.
        Map<Cell, Place> places = new HashMap<>();
        Function<Cell, Place> look = c -> new Place(c, !canPass.test(c) ? 0 : hasBundle.test(c) ? BUNDLE : touchesSurface.test(c) ? SURFACE : AIR);
        for (int estimate : ESTIMATES) {
            for (Place place : places.values()) place.ways.clear();
            PriorityQueue<Step> queue = new PriorityQueue<>(PRIORITY);
            queue.add(new Step(places.computeIfAbsent(from, look), null, null, 1, 0, 0, 0));
            int sequence = 1;
            int visited = 0;
            while (!queue.isEmpty() && visited < VISIT_LIMIT) {
                Step current = queue.remove();
                Side arrival = current.arrival();
                if (arrival != null && !holds(current.place().ways.get(arrival), current)) continue;
                visited++;
                Cell cell = current.place().cell;
                if (cell.equals(to)) return Optional.of(path(current));
                for (Side side : Side.ALL) {
                    if (arrival != null && side == arrival.opposite()) continue;
                    Cell next = cell.step(side);
                    int cells = current.cells() + 1;
                    long distance = distance(next, to);
                    if (cells + distance > maxCells) continue;
                    Place place = places.computeIfAbsent(next, look);
                    if (place.cost == 0) continue;
                    int cost = current.cost() + place.cost + (arrival == null || arrival == side ? 0 : TURN);
                    Step candidate = new Step(place, side, current, cells, cost, cost + estimate * distance, sequence++);
                    List<Step> labels = place.ways.computeIfAbsent(side, ignored -> new ArrayList<>(2));
                    // A more expensive prefix can still fit the cable length where a cheaper one cannot.
                    if (beaten(labels, candidate)) continue;
                    labels.removeIf(label -> dominates(candidate, label));
                    labels.add(candidate);
                    queue.add(candidate);
                }
            }
            if (queue.isEmpty()) return Optional.empty();
        }
        return Optional.empty();
    }

    /** Whether {@code end} lies in a small closed space that {@code other} is not in, such as a loop of the cable itself. */
    private static boolean shutIn(Cell end, Cell other, Predicate<Cell> canPass) {
        if (end.equals(other)) return false;
        Set<Cell> seen = new HashSet<>(Set.of(end));
        Deque<Cell> todo = new ArrayDeque<>(seen);
        while (!todo.isEmpty()) {
            Cell cell = todo.remove();
            for (Side side : Side.ALL) {
                Cell next = cell.step(side);
                if (next.equals(other)) return false;
                if (!canPass.test(next) || !seen.add(next)) continue;
                if (seen.size() > POCKET) return false;
                todo.add(next);
            }
        }
        return true;
    }

    /** Whether this very step is still there. Comparing steps by value would walk back along both routes. */
    private static boolean holds(List<Step> labels, Step step) {
        for (Step label : labels) if (label == step) return true;
        return false;
    }

    private static boolean beaten(List<Step> labels, Step step) {
        for (Step label : labels) if (dominates(label, step)) return true;
        return false;
    }

    private static boolean dominates(Step left, Step right) {
        return left.cells() <= right.cells() && left.cost() <= right.cost();
    }

    private static long distance(Cell a, Cell b) {
        return Math.abs((long) a.x() - b.x()) + Math.abs((long) a.y() - b.y()) + Math.abs((long) a.z() - b.z());
    }

    private static List<Cell> path(Step end) {
        List<Cell> path = new ArrayList<>(end.cells());
        for (Step step = end; step != null; step = step.previous()) path.add(step.place().cell);
        Collections.reverse(path);
        return List.copyOf(path);
    }
}
