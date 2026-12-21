package dev.siliconics.core.net;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Places the devices of a network map as a tree, the same way every time for the same network. */
public final class MapLayout {
    /** A place in grid cells. Row 0 is the root, and a parent sits midway over its children. */
    public record Point(double column, int row) {}

    private MapLayout() {}

    /** @param links pairs of device ids. @param root the device at the top, which should be the one everything hangs from. */
    public static Map<Long, Point> of(Collection<Long> devices, List<long[]> links, long root) {
        Map<Long, TreeSet<Long>> near = new HashMap<>();
        for (long id : devices) near.put(id, new TreeSet<>());
        for (long[] l : links) {
            if (l[0] == l[1] || !near.containsKey(l[0]) || !near.containsKey(l[1])) continue;
            near.get(l[0]).add(l[1]);
            near.get(l[1]).add(l[0]);
        }
        // Breadth first, so that each device hangs under the nearest way to the root.
        Map<Long, List<Long>> children = new HashMap<>();
        List<Long> roots = new ArrayList<>();
        List<Long> order = new ArrayList<>(new TreeSet<>(devices));
        if (order.remove(root)) order.addFirst(root);
        for (long start : order) {
            if (children.containsKey(start)) continue;
            roots.add(start);
            var todo = new ArrayDeque<Long>(List.of(start));
            children.put(start, new ArrayList<>());
            while (!todo.isEmpty()) {
                long at = todo.remove();
                for (long next : near.get(at)) {
                    if (children.containsKey(next)) continue;
                    children.put(next, new ArrayList<>());
                    children.get(at).add(next);
                    todo.add(next);
                }
            }
        }
        Map<Long, Point> out = new HashMap<>();
        int[] column = {0};
        for (long start : roots) place(start, 0, children, column, out);
        return out;
    }

    private static double place(long id, int row, Map<Long, List<Long>> children, int[] column, Map<Long, Point> out) {
        List<Long> below = children.get(id);
        double at;
        if (below.isEmpty()) at = column[0]++;
        else {
            double first = 0, last = 0;
            for (int i = 0; i < below.size(); i++) {
                last = place(below.get(i), row + 1, children, column, out);
                if (i == 0) first = last;
            }
            at = (first + last) / 2;
        }
        out.put(id, new Point(at, row));
        return at;
    }
}
