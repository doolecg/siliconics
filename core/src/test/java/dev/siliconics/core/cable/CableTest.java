package dev.siliconics.core.cable;

import dev.siliconics.core.Seq;
import dev.siliconics.core.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CableTest {
    private static final Cell ORIGIN = new Cell(0, 0, 0);

    private static Route route(CableType type, Side a, Side b) {
        return new Route(type, List.of(ORIGIN), List.of(new End(ORIGIN, a), new End(ORIGIN, b)));
    }

    @Test void neverOverlaps() {
        Random random = new Random(22);
        for (int trial = 0; trial < 10_000; trial++) {
            Occupancy occupancy = new Occupancy();
            List<Box> previous = new ArrayList<>();
            for (int run = 0; run < 9; run++) {
                Side a = Side.ALL[random.nextInt(6)];
                Side b = Side.ALL[random.nextInt(6)];
                CableType kind = CableType.values()[random.nextInt(CableType.values().length)];
                Route route = route(kind, a, b);
                int place = Places.pick(route, occupancy, random.nextInt(9));
                if (place < 0) continue;
                List<Box> pieces = Curve.cell(place, kind, Curve.ways(route, 0, (c, s) -> 0));
                for (Box piece : pieces) for (Box other : previous) {
                    Aabb p = piece.bounds(), q = other.bounds();
                    assertTrue(Math.min(p.x1(), q.x1()) - Math.max(p.x0(), q.x0()) <= .001
                            || Math.min(p.y1(), q.y1()) - Math.max(p.y0(), q.y0()) <= .001
                            || Math.min(p.z1(), q.z1()) - Math.max(p.z0(), q.z0()) <= .001);
                }
                occupancy.add(ORIGIN, pieces);
                previous.addAll(pieces);
            }
        }
    }

    @Test void fullBlockRefusesTenth() {
        Route route = route(CableType.CAT5E, Side.WEST, Side.EAST);
        Occupancy occupancy = new Occupancy();
        for (int i = 0; i < 9; i++) {
            assertEquals(i, Places.pick(route, occupancy, i));
            occupancy.add(ORIGIN, Curve.cell(i, route.type(), Curve.ways(route, 0, (c, s) -> 0)));
        }
        assertEquals(-1, Places.pick(route, occupancy, 0));
        for (int i = 0; i < 20_000; i++) Places.pick(route, occupancy, 0);
        long start = System.nanoTime();
        int total = 0;
        for (int i = 0; i < 20_000; i++) total += Places.pick(route, occupancy, 0);
        assertEquals(-20_000, total);
        System.out.printf(Locale.ROOT, "Full-bundle pick: %.1f microseconds (indicative, shared machine)%n",
                (System.nanoTime() - start) / 20_000_000.0);
    }

    /** Machines side by side, each joined to the next by a cable behind them: every machine but the end ones holds two plugs on one face. */
    @Test void twoPlugsFitOneFace() {
        for (CableType type : CableType.values()) for (Side face : Side.ALL) for (Side along : Side.ALL) {
            if (type == CableType.HEAVY) continue;
            if (along.axis() == face.axis()) continue;
            Occupancy taken = new Occupancy();
            Cell at = ORIGIN;
            for (int i = 0; i < 4; i++) {
                Cell next = at.step(along);
                Route route = new Route(type, List.of(at, next), List.of(new End(at, face), new End(next, face)));
                int place = Places.pick(route, taken);
                assertTrue(place >= 0, type + " cable " + i + " along " + along + " into " + face);
                for (int c = 0; c < 2; c++) taken.add(route.cells().get(c), Curve.cell(place, type, Curve.ways(route, c, (cell, side) -> 0)));
                at = next;
            }
        }
    }

    /** The thick cable has a face to itself, and still goes round a corner from any face to any other. */
    @Test void heavyCableFitsEveryWay() {
        for (Side a : Side.ALL) for (Side b : Side.ALL) if (a != b) assertTrue(Places.pick(route(CableType.HEAVY, a, b), new Occupancy()) >= 0, a + " to " + b);
    }

    /** Something narrow at the end of a cable takes a plug in a few places only. */
    @Test void pickKeepsToPlacesThatFit() {
        Route route = route(CableType.CAT5E, Side.WEST, Side.EAST);
        assertEquals(4, Places.pick(route, new Occupancy(), 2, place -> place >= 4));
        assertEquals(6, Places.pick(route, new Occupancy(), 6, place -> place >= 4));
        assertEquals(-1, Places.pick(route, new Occupancy(), 0, place -> false));
    }

    @Test void noClearPlaceGivesMinusOne() {
        Occupancy occupancy = new Occupancy();
        Aabb part = new Aabb(0, 0, 0, 16, 16, 16);
        occupancy.addPart(ORIGIN, Side.UP, part);
        Route route = route(CableType.FIBRE, Side.WEST, Side.EAST);
        assertEquals(-1, Places.pick(route, occupancy, 3));
        occupancy.removePart(ORIGIN, Side.UP, part);
        assertEquals(3, Places.pick(route, occupancy, 3));
    }

    @Test void bendUsesThreePieces() {
        var boxes = Curve.cell(0, CableType.CAT5E, List.of(new Way(Side.WEST, false, 0), new Way(Side.UP, false, 0)));
        assertEquals(List.of(22.5, 45.0, 67.5), boxes.stream().filter(b -> b.turn() != null)
                .map(b -> Math.round(b.turn().degrees() * 10) / 10.0).distinct().toList());
    }

    /** The corners of a piece at its low or high end, after its slant and turn. */
    private static List<double[]> corners(Box b, boolean high) {
        Aabb a = b.box();
        double[][] ends = {{a.x0(), a.y0(), a.z0()}, {a.x1(), a.y1(), a.z1()}};
        Slant s = b.slant();
        List<double[]> out = new ArrayList<>();
        int u = (b.axis() + 1) % 3, v = (b.axis() + 2) % 3;
        for (int i = 0; i < 4; i++) {
            double[] p = new double[3];
            p[b.axis()] = ends[high ? 1 : 0][b.axis()];
            p[u] = ends[i & 1][u];
            p[v] = ends[i >> 1][v];
            p[s.axis()] += (high ? s.high() : s.low()) * (p[s.across()] - s.middle());
            Turn t = b.turn();
            if (t != null) {
                int along = (t.axis() + 1) % 3, across = (t.axis() + 2) % 3;
                double[] o = {t.ox(), t.oy(), t.oz()};
                double angle = Math.toRadians(t.degrees()), x = p[along] - o[along], y = p[across] - o[across];
                p[along] = o[along] + x * Math.cos(angle) - y * Math.sin(angle);
                p[across] = o[across] + x * Math.sin(angle) + y * Math.cos(angle);
            }
            out.add(p);
        }
        return out;
    }
    private static boolean same(List<double[]> one, List<double[]> other) {
        return one.stream().allMatch(p -> other.stream().anyMatch(q -> Math.abs(p[0] - q[0]) + Math.abs(p[1] - q[1]) + Math.abs(p[2] - q[2]) < 1e-9));
    }

    @Test void piecesOfEveryBendMeetExactly() {
        for (Side first : Side.ALL) for (Side second : Side.ALL) for (CableType type : CableType.values()) {
            if (first.axis() == second.axis()) continue;
            var jackets = Curve.cell(4, type, List.of(new Way(first, false, 0), new Way(second, false, 0))).stream().filter(b -> b.look() == Look.JACKET).toList();
            assertEquals(10, jackets.size());
            // Four joints, each made of two layers, and every joint is shared by the ends of exactly two pieces.
            int met = 0;
            for (int i = 0; i < jackets.size(); i++) for (int j = i + 1; j < jackets.size(); j++)
                for (boolean a : new boolean[] {false, true}) for (boolean b : new boolean[] {false, true}) if (same(corners(jackets.get(i), a), corners(jackets.get(j), b))) met++;
            assertEquals(8, met, first + " to " + second + " " + type);
        }
    }

    @Test void bendTightensWhereSpaceIsShort() {
        var pieces = Curve.cell(0, CableType.CAT5E, List.of(new Way(Side.WEST, true, 6), new Way(Side.UP, false, 0)));
        Box first = pieces.stream().filter(b -> b.turn() != null).findFirst().orElseThrow();
        assertEquals(7.383521559941522, first.turn().ox(), 1e-6);
        assertEquals(6, pieces.get(0).box().x0());
        assertEquals(7.2, pieces.get(0).box().x1());
    }

    @Test void matchesPythonModel() {
        assertEquals(5, Places.x(1));
        assertEquals(11, Places.z(1));
        assertEquals(8, Places.z(3));
        var straight = Curve.cell(1, CableType.FIBRE, List.of(new Way(Side.SOUTH, true, 2)));
        assertEquals(new Aabb(4.23, 4.23, 12.8, 5.77, 5.77, 14), straight.get(0).box());
        assertEquals(new Aabb(4.35, 4.623, 11, 5.65, 5.377, 14), straight.get(1).box());
        assertEquals(new Aabb(3.5, 7.2, 3.5, 12.5, 8.8, 12.5), Curve.strap(List.of(1, 2), 1).get(0).box());
        Cell next = ORIGIN.step(Side.EAST);
        Route route = new Route(CableType.CAT5E, List.of(ORIGIN, next),
                List.of(new End(ORIGIN, Side.NORTH), new End(ORIGIN, Side.UP), new End(next, Side.EAST)));
        assertEquals(List.of(new Way(Side.NORTH, true, 1), new Way(Side.EAST, false, 0), new Way(Side.UP, true, 1)),
                Curve.ways(route, 0, (c, s) -> s == Side.EAST ? 0 : 1));
    }

    @Test void settlingMovesOneRunWhenBothPreferTheSamePlace() {
        Route route = route(CableType.CAT5E, Side.WEST, Side.EAST);
        var occupancy = new Occupancy();
        assertEquals(List.of(3, 0), Places.settle(List.of(route, route), occupancy, List.of(3, 3)).orElseThrow());
        assertEquals(3, Places.pick(route, occupancy, 3));
    }

    @Test void partDepthUsesTheMountingPlateAndClearanceUsesAllItsPieces() {
        var occupancy = new Occupancy();
        occupancy.addPart(ORIGIN, Side.WEST, new Aabb(0, 2, 2, 1.2, 14, 14));
        occupancy.addPart(ORIGIN, Side.WEST, new Aabb(1.2, 7, 7, 1.5, 9, 9));
        assertEquals(1.2, occupancy.stop(ORIGIN, Side.WEST));
        var route = route(CableType.CAT5E, Side.WEST, Side.EAST);
        var pieces = Curve.cell(0, route.type(), Curve.ways(route, 0, occupancy::stop));
        assertFalse(occupancy.clear(ORIGIN, pieces));
        assertEquals(0, Places.pick(route, occupancy, 0));
    }

    @Test void followsExistingBundle() {
        Cell end = new Cell(3, 0, 0);
        var path = RouteFinder.find(ORIGIN, end, 6, c -> c.z() == 0, c -> c.y() == 1, c -> c.y() == 0).orElseThrow();
        assertEquals(List.of(ORIGIN, new Cell(0, 1, 0), new Cell(1, 1, 0), new Cell(2, 1, 0), new Cell(3, 1, 0), end), path);
    }

    @Test void reachesFullLengthInOpenSpace() {
        Cell end = new Cell(60, 10, 29);
        assertEquals(100, RouteFinder.find(ORIGIN, end, 100, c -> c.y() >= 0, c -> false, c -> c.y() == 0).orElseThrow().size());
        assertEquals(100, RouteFinder.find(ORIGIN, new Cell(99, 0, 0), 100, c -> c.y() >= 0, c -> false, c -> c.y() == 0).orElseThrow().size());
    }

    @Test void findsWayRoundAWall() {
        Cell end = new Cell(2, 0, 0);
        var path = RouteFinder.find(ORIGIN, end, 5, c -> c.x() != 1 || c.y() != 0, c -> false, c -> false).orElseThrow();
        assertEquals(5, path.size());
        assertEquals(end, Seq.last(path));
        assertTrue(path.stream().anyMatch(c -> c.x() == 1 && c.y() != 0));
    }

    @Test void givesUpWhenBoxedIn() {
        assertTrue(RouteFinder.find(ORIGIN, new Cell(1, 0, 0), 100, ORIGIN::equals, c -> false, c -> false).isEmpty());
        assertEquals(List.of(ORIGIN), RouteFinder.find(ORIGIN, ORIGIN, 1, ORIGIN::equals, c -> false, c -> false).orElseThrow());
    }

    /** The preview searches again whenever the player looks at another block, so a search may not read the world over and over. */
    @Test void looksAtFewBlocks() {
        int[] looks = {0};
        Cell shut = new Cell(8, 0, 5);
        java.util.function.Predicate<Cell> open = c -> c.y() >= 0 && (c.equals(shut) || c.toward(shut) == null);
        java.util.function.Predicate<Cell> count = c -> { looks[0]++; return c.y() == 0; };
        assertTrue(RouteFinder.find(ORIGIN, shut, 1_000, open, c -> false, count).isEmpty());
        assertEquals(0, looks[0], "an end that is shut in needs no search");
        assertTrue(RouteFinder.find(ORIGIN, new Cell(40, 0, 10), 1_000, c -> c.y() >= 0, c -> false, count).isPresent());
        assertTrue(looks[0] < 20_000, "looked " + looks[0] + " times");
        // Told that there are no cables, it need not look for a way along one.
        looks[0] = 0;
        assertTrue(RouteFinder.find(ORIGIN, new Cell(40, 0, 10), 1_000, c -> c.y() >= 0, c -> false, count, List.of()).isPresent());
        assertTrue(looks[0] < 2_500, "looked " + looks[0] + " times with all cables known");
    }

    /** Knowing where the cables lie makes the search shorter. It may not make the way any worse, nor miss one. */
    @Test void knownCablesGiveAsGoodAWay() {
        var random = new java.util.Random(5);
        for (int world = 0; world < 25; world++) {
            var solid = new java.util.HashSet<Cell>();
            var cables = new java.util.LinkedHashSet<Cell>();
            for (int i = 0; i < 90; i++) solid.add(new Cell(random.nextInt(24), random.nextInt(3), random.nextInt(16)));
            for (int i = 0; i < world / 5 * 2; i++) {
                int y = random.nextInt(3), z = random.nextInt(16);
                for (int x = random.nextInt(12), end = x + 12; x < end; x++) cables.add(new Cell(x, y, z));
            }
            solid.removeAll(cables);
            Cell from = new Cell(-1, 0, random.nextInt(16)), to = new Cell(24, random.nextInt(3), random.nextInt(16));
            java.util.function.Predicate<Cell> open = c -> c.y() >= 0 && !solid.contains(c);
            java.util.function.Predicate<Cell> touches = c -> java.util.Arrays.stream(Side.ALL).anyMatch(s -> !open.test(c.step(s)));
            var before = RouteFinder.find(from, to, 80, open, cables::contains, touches).orElseThrow();
            var now = RouteFinder.find(from, to, 80, open, cables::contains, touches, cables).orElseThrow();
            assertEquals(to, now.get(now.size() - 1));
            assertEquals(now.size(), new java.util.HashSet<>(now).size());
            for (int i = 1; i < now.size(); i++) assertTrue(open.test(now.get(i)) && now.get(i - 1).toward(now.get(i)) != null);
            int worst = cost(before, cables::contains, touches);
            assertTrue(cost(now, cables::contains, touches) <= worst, "world " + world + ": " + cost(now, cables::contains, touches) + " where " + worst + " would do");
        }
    }
    private static int cost(List<Cell> way, java.util.function.Predicate<Cell> cable, java.util.function.Predicate<Cell> touches) {
        int cost = 0;
        for (int i = 1; i < way.size(); i++) {
            cost += cable.test(way.get(i)) ? 2 : touches.test(way.get(i)) ? 10 : 12;
            if (i > 1 && way.get(i - 2).toward(way.get(i - 1)) != way.get(i - 1).toward(way.get(i))) cost++;
        }
        return cost;
    }
}
