package dev.siliconics.core.cable;

import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

public final class RouteFinder {
    /** How many steps a search may look at with one estimate. Through nothing but air the first would use them all up and find no better way. */
    private static final int VISIT_LIMIT = 20_000, AIR_LIMIT = 3_000;
    /** The same for the second estimate where the cables are known. What it has not found by then, it does not find with more. */
    private static final int SECOND_LIMIT = 5_000;
    /**
     * An end with no more free blocks around it than this is known to be shut in without a full search. Most searches are over
     * before so many blocks are counted, so at first only a small space is looked for, and a large one after that many steps.
     */
    private static final int POCKET = 4_000, SMALL_POCKET = 300, LONG = 1_500;
    private static final int BUNDLE = 2, SURFACE = 10, AIR = 12, TURN = 1;
    /**
     * How much each remaining block is taken to cost at the least, beside what {@link Least} says. That is never too much, which
     * gives the best route. A long way can need too many visits for it, so the later ones head more directly for the end.
     */
    private static final int[] ESTIMATES = {0, 6, AIR};
    /** With more cables around than this, working out the ways between them would take longer than it saves. */
    private static final int BUNDLES = 1_000;

    /** What is known of a block: what a cable pays to enter it, 0 if it cannot, and the best ways there by the side they came in from. */
    private static final class Place {
        final Cell cell;
        final int cost;
        long least = -1;
        /** By the side a way came in from. */
        final List<List<Step>> ways = new ArrayList<>();
        /** The blocks beside it that were looked at. */
        final Place[] beside = new Place[Side.ALL.length];
        Place(Cell cell, int cost) {
            this.cell = cell;
            this.cost = cost;
            for (int i = 0; i < Side.ALL.length; i++) ways.add(new ArrayList<>(2));
        }
    }
    /** @param arrival the way it was going when it came in, or null at the start */
    private record Step(Place place, Side arrival, Step previous, int cells, int cost, int total) {}

    /** Steps by what they come to in all, and those that come to the same in the order they were found. Sorting them would take a third of the search. */
    private static final class Queue {
        private final List<ArrayDeque<Step>> byTotal = new ArrayList<>();
        private int size, least;
        boolean isEmpty() { return size == 0; }
        void add(Step step) {
            while (byTotal.size() <= step.total) byTotal.add(null);
            ArrayDeque<Step> same = byTotal.get(step.total);
            if (same == null) byTotal.set(step.total, same = new ArrayDeque<>());
            same.add(step);
            least = size++ == 0 ? step.total : Math.min(least, step.total);
        }
        Step remove() {
            while (byTotal.get(least) == null || byTotal.get(least).isEmpty()) least++;
            size--;
            return byTotal.get(least).remove();
        }
    }

    /**
     * The least that a way from a block to the end can cost: every block costs as much as one with a cable, and those without
     * one cost what a surface does. How many of these there must be follows from how far apart the cables lie. With nothing
     * known of cables each block could have one, and the search would look at thousands of blocks that lead nowhere.
     */
    private static final class Least {
        private final Cell to;
        private final boolean known;
        private final int[] x, y, z;
        /** For each block with a cable, how many without one a way from there must still go through. */
        private final int[] bare;

        Least(Cell to, Collection<Cell> bundles) {
            this.to = to;
            known = bundles != null;
            int n = known ? bundles.size() : 0, at = 0;
            x = new int[n]; y = new int[n]; z = new int[n]; bare = new int[n];
            if (!known) return;
            int nearest = Integer.MAX_VALUE;
            for (Cell c : bundles) {
                x[at] = c.x(); y[at] = c.y(); z[at] = c.z();
                // The end may have a cable itself.
                bare[at] = (int) Math.max(0, distance(c, to) - 1);
                nearest = Math.min(nearest, bare[at++]);
            }
            if (n > BUNDLES) Arrays.fill(bare, nearest);
            else join();
        }

        /** A way may go from cable to cable. */
        private void join() {
            int n = bare.length;
            boolean[] done = new boolean[n];
            for (int round = 0; round < n; round++) {
                int next = -1, most = 0;
                for (int i = 0; i < n; i++) if (!done[i]) {
                    if (next < 0 || bare[i] < bare[next]) next = i;
                    most = Math.max(most, bare[i]);
                }
                if (bare[next] == most) return;
                done[next] = true;
                int a = x[next], b = y[next], c = z[next], more = bare[next] - 1;
                for (int i = 0; i < n; i++) bare[i] = Math.min(bare[i], Math.max(more + 1, Math.abs(x[i] - a) + Math.abs(y[i] - b) + Math.abs(z[i] - c) + more));
            }
        }

        long from(Cell cell) {
            long all = distance(cell, to);
            if (!known || all == 0) return BUNDLE * all;
            int a = cell.x(), b = cell.y(), c = cell.z(), least = (int) Math.min(Integer.MAX_VALUE, all - 1);
            for (int i = 0; i < bare.length; i++) least = Math.min(least, Math.max(0, Math.abs(x[i] - a) + Math.abs(y[i] - b) + Math.abs(z[i] - c) - 1) + bare[i]);
            return BUNDLE * all + (SURFACE - BUNDLE) * (long) least;
        }
    }

    private RouteFinder() {}

    /** Finds a route using at most maxCells blocks, including both endpoints. */
    public static Optional<List<Cell>> find(Cell from, Cell to, int maxCells, Predicate<Cell> canPass,
                                            Predicate<Cell> hasBundle, Predicate<Cell> touchesSurface) {
        return find(from, to, maxCells, canPass, hasBundle, touchesSurface, null);
    }

    /** @param bundles every block near the way for which {@code hasBundle} holds, or null if that is not known. Knowing it makes the search much shorter. */
    public static Optional<List<Cell>> find(Cell from, Cell to, int maxCells, Predicate<Cell> canPass,
                                            Predicate<Cell> hasBundle, Predicate<Cell> touchesSurface, Collection<Cell> bundles) {
        if (distance(from, to) >= maxCells || !canPass.test(from) || !canPass.test(to) || shutIn(to, from, canPass, bundles == null ? POCKET : SMALL_POCKET)) return Optional.empty();
        // The same blocks come up many times, from every side and with each estimate. Asking about one reads the blocks around it.
        Map<Cell, Place> places = new HashMap<>();
        Function<Cell, Place> look = c -> new Place(c, !canPass.test(c) ? 0 : hasBundle.test(c) ? BUNDLE : touchesSurface.test(c) ? SURFACE : AIR);
        Least least = new Least(to, bundles);
        // No cable lies where it would help, so the second estimate says no more than the first.
        boolean alone = bundles != null && least.from(from) > 8 * distance(from, to);
        for (int estimate : ESTIMATES) {
            if (alone && estimate == 6) continue;
            for (Place place : places.values()) place.ways.forEach(List::clear);
            Queue queue = new Queue();
            queue.add(new Step(places.computeIfAbsent(from, look), null, null, 1, 0, 0));
            int visited = 0, limit = bundles == null || estimate == AIR ? VISIT_LIMIT : estimate > 0 ? SECOND_LIMIT : alone ? AIR_LIMIT : VISIT_LIMIT;
            while (!queue.isEmpty() && visited < limit) {
                Step current = queue.remove();
                Side arrival = current.arrival();
                if (arrival != null && !holds(current.place().ways.get(arrival.ordinal()), current)) continue;
                visited++;
                if (bundles != null && estimate == 0 && visited == LONG && shutIn(to, from, canPass, POCKET)) return Optional.empty();
                Cell cell = current.place().cell;
                if (cell.equals(to)) return Optional.of(path(current));
                for (Side side : Side.ALL) {
                    if (arrival != null && side == arrival.opposite()) continue;
                    Place place = current.place().beside[side.ordinal()];
                    Cell next = place == null ? cell.step(side) : place.cell;
                    int cells = current.cells() + 1;
                    long distance = distance(next, to);
                    if (cells + distance > maxCells) continue;
                    if (place == null) current.place().beside[side.ordinal()] = place = places.computeIfAbsent(next, look);
                    if (place.cost == 0) continue;
                    int cost = current.cost() + place.cost + (arrival == null || arrival == side ? 0 : TURN);
                    if (place.least < 0) place.least = least.from(next);
                    Step candidate = new Step(place, side, current, cells, cost, (int) (cost + Math.max(place.least, estimate * distance) + (bundles == null ? 0 : TURN * turns(side, next, to))));
                    List<Step> labels = place.ways.get(side.ordinal());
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

    /** How many turns are still to come at the least, for a way that goes in this direction. */
    private static int turns(Side going, Cell at, Cell to) {
        int x = to.x() - at.x(), y = to.y() - at.y(), z = to.z() - at.z();
        int axes = (x == 0 ? 0 : 1) + (y == 0 ? 0 : 1) + (z == 0 ? 0 : 1);
        return going.dx * x + going.dy * y + going.dz * z > 0 ? axes - 1 : axes;
    }

    /** Whether {@code end} lies in a small closed space that {@code other} is not in, such as a loop of the cable itself. */
    private static boolean shutIn(Cell end, Cell other, Predicate<Cell> canPass, int most) {
        if (end.equals(other)) return false;
        Set<Cell> seen = new HashSet<>(Set.of(end));
        Deque<Cell> todo = new ArrayDeque<>(seen);
        while (!todo.isEmpty()) {
            Cell cell = todo.remove();
            for (Side side : Side.ALL) {
                Cell next = cell.step(side);
                if (next.equals(other)) return false;
                if (!canPass.test(next) || !seen.add(next)) continue;
                if (seen.size() > most) return false;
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
