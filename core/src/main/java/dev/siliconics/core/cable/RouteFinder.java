package dev.siliconics.core.cable;

import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import java.util.*;
import java.util.function.Predicate;

public final class RouteFinder {
    private static final int VISIT_LIMIT = 20_000;
    private static final int BUNDLE = 2, SURFACE = 10, AIR = 12, TURN = 1;
    /**
     * How much each remaining block is taken to cost. The first is never too much, which gives the best route.
     * A long way can need too many visits for that, so the later ones head more directly for the end.
     */
    private static final int[] ESTIMATES = {BUNDLE, 6, AIR};

    private record State(Cell cell, Side arrival) {}
    private record Step(State state, Step previous, int cells, int cost, long total, int order) {}

    private static final Comparator<Step> PRIORITY = Comparator.comparingLong(Step::total).thenComparingInt(Step::order);

    private RouteFinder() {}

    /** Finds a route using at most maxCells blocks, including both endpoints. */
    public static Optional<List<Cell>> find(Cell from, Cell to, int maxCells, Predicate<Cell> canPass,
                                            Predicate<Cell> hasBundle, Predicate<Cell> touchesSurface) {
        if (distance(from, to) >= maxCells || !canPass.test(from) || !canPass.test(to)) return Optional.empty();
        for (int estimate : ESTIMATES) {
            Step start = new Step(new State(from, null), null, 1, 0, 0, 0);
            PriorityQueue<Step> queue = new PriorityQueue<>(PRIORITY);
            Map<State, List<Step>> frontier = new HashMap<>();
            queue.add(start);
            frontier.put(start.state(), new ArrayList<>(List.of(start)));
            int sequence = 1;
            int visited = 0;
            while (!queue.isEmpty() && visited < VISIT_LIMIT) {
                Step current = queue.remove();
                if (!frontier.get(current.state()).contains(current)) continue;
                visited++;
                Cell cell = current.state().cell();
                if (cell.equals(to)) return Optional.of(path(current));
                Side arrival = current.state().arrival();
                for (Side side : Side.ALL) {
                    if (arrival != null && side == arrival.opposite()) continue;
                    Cell next = cell.step(side);
                    int cells = current.cells() + 1;
                    long distance = distance(next, to);
                    if (cells + distance > maxCells || !canPass.test(next)) continue;
                    int cost = current.cost() + (hasBundle.test(next) ? BUNDLE : touchesSurface.test(next) ? SURFACE : AIR)
                            + (arrival == null || arrival == side ? 0 : TURN);
                    Step candidate = new Step(new State(next, side), current, cells, cost, cost + estimate * distance, sequence++);
                    List<Step> labels = frontier.computeIfAbsent(candidate.state(), ignored -> new ArrayList<>());
                    // A more expensive prefix can still fit the cable length where a cheaper one cannot.
                    if (labels.stream().anyMatch(label -> dominates(label, candidate))) continue;
                    labels.removeIf(label -> dominates(candidate, label));
                    labels.add(candidate);
                    queue.add(candidate);
                }
            }
            if (queue.isEmpty()) return Optional.empty();
        }
        return Optional.empty();
    }

    private static boolean dominates(Step left, Step right) {
        return left.cells() <= right.cells() && left.cost() <= right.cost();
    }

    private static long distance(Cell a, Cell b) {
        return Math.abs((long) a.x() - b.x()) + Math.abs((long) a.y() - b.y()) + Math.abs((long) a.z() - b.z());
    }

    private static List<Cell> path(Step end) {
        List<Cell> path = new ArrayList<>(end.cells());
        for (Step step = end; step != null; step = step.previous()) path.add(step.state().cell());
        Collections.reverse(path);
        return List.copyOf(path);
    }
}
