package dev.siliconics.core.whole;

import dev.siliconics.core.Cell;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Where every block of a large structure stands. It is read from the file that is written when the model of the structure is cut
 * into pieces, so the shape that is checked and the pieces that are shown cannot differ. All places are seen from the core, while
 * the front faces north.
 */
public final class Plan {
    /** What has to stand at a place. Nothing may stand at an {@code EMPTY} one. The port stands at one {@code SOCKET}, and a frame at all others. */
    public enum Kind { FRAME, SOCKET, CORE, GLASS, EMPTY }

    /** What a piece fills of its block, in sixteenths. */
    public record Box(int x0, int y0, int z0, int x1, int y1, int z1) {}

    /** @param part the number of a frame or socket, from 1, or 0 for anything else */
    public record Place(Cell at, Kind kind, int part, Box box) {}

    private final List<Place> places;
    private final Map<Integer, Place> parts = new HashMap<>();
    private final Place core;

    private Plan(List<Place> places, Place core) {
        this.places = List.copyOf(places);
        this.core = core;
        for (Place p : places) if (p.part != 0 && parts.put(p.part, p) != null) throw new IllegalArgumentException("two frames have the number " + p.part);
        for (int i = 1; i <= parts.size(); i++) if (!parts.containsKey(i)) throw new IllegalArgumentException("no frame has the number " + i);
    }

    /** Reads lines of: x y z kind part and the six numbers of a box. Lines that start with # say something to people. */
    public static Plan read(String text) {
        List<Place> read = new ArrayList<>();
        for (String line : text.lines().toList()) {
            if (line.isBlank() || line.startsWith("#")) continue;
            String[] a = line.trim().split(" +");
            int[] n = new int[a.length];
            for (int i = 0; i < a.length; i++) if (i != 3) n[i] = Integer.parseInt(a[i]);
            read.add(new Place(new Cell(n[0], n[1], n[2]), Kind.valueOf(a[3].toUpperCase(Locale.ROOT)), n[4], new Box(n[5], n[6], n[7], n[8], n[9], n[10])));
        }
        List<Place> cores = read.stream().filter(p -> p.kind == Kind.CORE).toList();
        if (cores.size() != 1) throw new IllegalArgumentException("a structure needs one core and has " + cores.size());
        Cell o = cores.getFirst().at;
        List<Place> out = new ArrayList<>();
        // From the floor up, which is also the order in which a player hears what is missing.
        read.stream().map(p -> new Place(new Cell(p.at.x() - o.x(), p.at.y() - o.y(), p.at.z() - o.z()), p.kind, p.part, p.box))
                .sorted(java.util.Comparator.comparingInt(p -> p.at.y())).forEach(out::add);
        return new Plan(out, out.stream().filter(p -> p.kind == Kind.CORE).findFirst().orElseThrow());
    }

    public List<Place> places() { return places; }
    public Place core() { return core; }
    public int frames() { return parts.size(); }
    public Place frame(int part) { return parts.get(part); }

    /** A place after so many quarter turns to the right, as seen from above. */
    public static Cell turned(Cell c, int quarters) {
        return switch (quarters & 3) {
            case 1 -> new Cell(-c.z(), c.y(), c.x());
            case 2 -> new Cell(-c.x(), c.y(), -c.z());
            case 3 -> new Cell(c.z(), c.y(), -c.x());
            default -> c;
        };
    }
    /** The same for what lies inside a block. */
    public static Box turned(Box b, int quarters) {
        return switch (quarters & 3) {
            case 1 -> new Box(16 - b.z1, b.y0, b.x0, 16 - b.z0, b.y1, b.x1);
            case 2 -> new Box(16 - b.x1, b.y0, 16 - b.z1, 16 - b.x0, b.y1, 16 - b.z0);
            case 3 -> new Box(b.z0, b.y0, 16 - b.x1, b.z1, b.y1, 16 - b.x0);
            default -> b;
        };
    }
}
