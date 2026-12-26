package dev.siliconics.core.cable;

import dev.siliconics.core.CableType;
import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.ToDoubleBiFunction;

public final class Curve {
    private static final double PLUG = 1.2;
    private static final double BEND = 2.25;
    /** A thick cable needs a wider bend, as a share of its radius, or its inside would fold over. */
    private static final double WIDE_BEND = 1.5;
    private static final double BOOT = .12;
    /** Half width of the jacket's narrow layers, as a share of its radius. */
    private static final double NARROW = .58;
    /** Two pieces of a bend meet in a plane at this slope. */
    private static final double MITRE = Math.tan(Math.PI / 16);
    /** How much thinner a cable is that branches off another, so that their flat sides are never level and cannot flicker. */
    private static final double THINNER = .03;
    private static final double[] ANGLES = {Math.PI / 8, Math.PI / 4, 3 * Math.PI / 8};
    private static final double STEP_DIVISOR = Math.cos(ANGLES[0]) + Math.cos(ANGLES[1]) + Math.cos(ANGLES[2]);

    private Curve() {}

    /** The first way anchors any bends. Stops are measured in sixteenths of a block. */
    public static List<Way> ways(Route route, int cellIndex, ToDoubleBiFunction<Cell, Side> stops) {
        Cell cell = route.cells().get(cellIndex);
        var plugs = new LinkedHashSet<Side>();
        for (End end : route.ends()) {
            if (end.cell().equals(cell)) plugs.add(end.side());
        }
        var sides = new LinkedHashSet<Side>();
        if (cellIndex > 0) sides.add(cell.toward(route.cells().get(cellIndex - 1)));
        if (cellIndex == 0 && !plugs.isEmpty()) sides.add(plugs.iterator().next());
        if (cellIndex + 1 < route.cells().size()) sides.add(cell.toward(route.cells().get(cellIndex + 1)));
        sides.addAll(plugs);
        return sides.stream().map(side -> new Way(side, plugs.contains(side), stops.applyAsDouble(cell, side))).toList();
    }

    /** Cable geometry in sixteenths of a block. */
    public static List<Box> cell(int place, CableType type, List<Way> ways) {
        if (ways.isEmpty()) return List.of();
        double[] point = Places.point(place);
        double radius = type.radius;
        List<Box> boxes = new ArrayList<>();
        double[] edge = new double[ways.size()];
        double[] reach = new double[ways.size()];
        for (int i = 0; i < ways.size(); i++) {
            Way way = ways.get(i);
            Side side = way.side();
            edge[i] = side.sign() > 0 ? 16 - way.stop() : way.stop();
            reach[i] = Math.abs(edge[i] - point[side.axis()]);
            if (way.plug()) {
                double inner = edge[i] - side.sign() * PLUG;
                Aabb sleeve = prism(point, side.axis(), Math.min(inner, edge[i]), Math.max(inner, edge[i]), radius + BOOT, -1);
                boxes.add(new Box(sleeve, null, null, Look.PLUG, side.axis(), sleeve));
                reach[i] -= PLUG;
            }
        }

        Side first = ways.getFirst().side();
        boolean branches = ways.size() > 2;
        double firstTrim = ways.size() == 1 ? 0 : Double.POSITIVE_INFINITY;
        Side firstBend = null;
        for (int i = 1; i < ways.size(); i++) {
            Side side = ways.get(i).side();
            boolean bends = side.axis() != first.axis();
            double trim = side == first.opposite() ? 0 : Math.min(Math.max(BEND, radius * WIDE_BEND), Math.min(reach[0], reach[i]));
            if (trim <= firstTrim) firstBend = bends ? side : null;
            firstTrim = Math.min(firstTrim, trim);
            double thick = branches && bends ? radius - THINNER * i : radius;
            leg(boxes, point, side, trim, edge[i], thick, bends ? first : null, bends ? slope(trim, thick) : 0);
            if (bends) bend(boxes, point, first, side, trim, thick);
        }
        // A cable that several others branch from has no one plane to meet them in, so it runs on into them.
        if (branches && firstBend != null) firstTrim = Math.max(0, firstTrim - radius * MITRE);
        leg(boxes, point, first, firstTrim, edge[0], radius, branches ? null : firstBend, slope(firstTrim, radius));
        return List.copyOf(boxes);
    }

    /** One bend with a straight piece on either side of it, for a cable that is drawn without a route. Edges are where the pieces end. */
    public static List<Box> corner(double[] point, Side first, double firstEdge, Side second, double secondEdge, double trim, double radius) {
        List<Box> boxes = new ArrayList<>();
        leg(boxes, point, first, trim, firstEdge, radius, second, slope(trim, radius));
        bend(boxes, point, first, second, trim, radius);
        leg(boxes, point, second, trim, secondEdge, radius, first, slope(trim, radius));
        return boxes;
    }

    /** The slope of the joints of a bend. Where the bend is very tight, its pieces are too short for the full slope. */
    private static double slope(double trim, double radius) { return Math.min(MITRE, .45 * trim / STEP_DIVISOR / radius); }

    /** @param towards the side the cable bends to at the inner end of the leg, or null if it does not */
    private static void leg(List<Box> boxes, double[] point, Side side, double trim, double edge, double radius, Side towards, double slope) {
        int axis = side.axis();
        double start = point[axis] + trim * side.sign();
        double low = Math.min(start, edge);
        double high = Math.max(start, edge);
        Slant slant = null;
        if (towards != null) {
            // The inside of a bend is shorter than the outside.
            double at = slope * side.sign() * towards.sign();
            slant = new Slant(axis, towards.axis(), point[towards.axis()], side.sign() > 0 ? at : 0, side.sign() > 0 ? 0 : at);
        }
        jacket(boxes, point, axis, low, high, radius, slant, null, prism(point, axis, low, high, radius, -1));
    }

    private static void bend(List<Box> boxes, double[] point, Side first, Side side, double trim, double radius) {
        int axis = 3 - first.axis() - side.axis();
        int along = (axis + 1) % 3;
        int across = (axis + 2) % 3;
        // Coming in against the first side and leaving by the other, the cable turns towards or away from its own second axis.
        double inside = first.axis() == along ? -first.sign() * side.sign() : first.sign() * side.sign();
        double slope = slope(trim, radius) * inside;
        double[] at = point.clone();
        at[first.axis()] += trim * first.sign();
        double step = trim / STEP_DIVISOR;
        for (double angle : ANGLES) {
            double[] direction = new double[3];
            direction[first.axis()] = -first.sign() * Math.cos(angle);
            direction[side.axis()] = side.sign() * Math.sin(angle);
            double[] mid = new double[3];
            double[] width = new double[3];
            for (int q = 0; q < 3; q++) {
                double delta = direction[q] * step;
                mid[q] = at[q] + delta / 2;
                at[q] += delta;
                width[q] = radius + Math.abs(direction[q]) * step / 2;
            }
            Turn turn = new Turn(axis, Math.toDegrees(Math.atan2(direction[across], direction[along])), mid[0], mid[1], mid[2]);
            Aabb bounds = new Aabb(mid[0] - width[0], mid[1] - width[1], mid[2] - width[2],
                    mid[0] + width[0], mid[1] + width[1], mid[2] + width[2]);
            jacket(boxes, mid, along, mid[along] - step / 2, mid[along] + step / 2, radius, new Slant(along, across, mid[across], slope, -slope), turn, bounds);
        }
    }

    private static void jacket(List<Box> boxes, double[] point, int axis, double low, double high, double radius, Slant slant, Turn turn, Aabb bounds) {
        for (int wide = 0; wide < 3; wide++) {
            if (wide != axis) boxes.add(new Box(prism(point, axis, low, high, radius, wide), turn, slant, Look.JACKET, axis, bounds));
        }
    }

    private static Aabb prism(double[] point, int axis, double low, double high, double radius, int wide) {
        double[] a = new double[3];
        double[] b = new double[3];
        for (int q = 0; q < 3; q++) {
            double half = wide < 0 || q == wide ? radius : radius * NARROW;
            a[q] = q == axis ? low : point[q] - half;
            b[q] = q == axis ? high : point[q] + half;
        }
        return new Aabb(a[0], a[1], a[2], b[0], b[1], b[2]);
    }

    /** A strap around the selected places, in sixteenths of a block. */
    public static List<Box> strap(List<Integer> places, int axis) {
        if (places.isEmpty()) return List.of();
        double[] low = {16, 16, 16};
        double[] high = {0, 0, 0};
        for (int place : places) {
            double[] point = Places.point(place);
            for (int q = 0; q < 3; q++) {
                low[q] = Math.min(low[q], point[q] - 1.5);
                high[q] = Math.max(high[q], point[q] + 1.5);
            }
        }
        low[axis] = 7.2;
        high[axis] = 8.8;
        Aabb box = new Aabb(low[0], low[1], low[2], high[0], high[1], high[2]);
        return List.of(new Box(box, null, null, Look.STRAP, axis, box));
    }
}
