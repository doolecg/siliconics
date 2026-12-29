package dev.siliconics.cable;

import dev.siliconics.block.ModelBox.Face;
import dev.siliconics.block.ModelBox;
import dev.siliconics.core.CableType;
import dev.siliconics.core.Side;
import dev.siliconics.core.cable.Aabb;
import dev.siliconics.core.cable.Box;
import dev.siliconics.core.cable.Curve;
import dev.siliconics.core.cable.Look;
import dev.siliconics.core.cable.Places;
import dev.siliconics.core.cable.Way;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.util.math.BlockPos;

/** Textures of cables. */
public final class StrandLook {
    private StrandLook() {}

    public static String texture(CableType type, int colour) {
        return "block/part/strand_" + (colour < 0 ? type.id : "dyed_" + EnumDyeColor.byMetadata(colour).getName());
    }

    static ModelBox box(Box b, Strand s) {
        Aabb a = b.box();
        if (b.look() == Look.PLUG) return new ModelBox(a.x0(), a.y0(), a.z0(), a.x1(), a.y1(), a.z1(), b.turn(), ModelBox.all(new Face("block/part/boot")));
        return jacket(b, texture(s.type(), s.colour()));
    }

    /** One piece of the jacket of a cable, with unstretched UVs even on bent segments and 2-block racks. */
    public static ModelBox jacket(Box b, String texture) {
        Aabb a = b.box();
        double lo = b.axis() == 0 ? a.x0() : b.axis() == 1 ? a.y0() : a.z0();
        double hi = b.axis() == 0 ? a.x1() : b.axis() == 1 ? a.y1() : a.z1();
        double len = Math.max(0.05, Math.min(16.0, hi - lo));
        double wrappedLo = lo - Math.floor(lo / 16.0) * 16.0;
        double u0 = wrappedLo + len <= 16.0 ? wrappedLo : Math.max(0.0, 16.0 - len);
        double u1 = u0 + len;
        Map<Side, Face> faces = new EnumMap<>(Side.class);
        for (Side f : Side.ALL) {
            // Two pieces that meet in a mitre hide each other's ends.
            if (f.axis() == b.axis() && b.slant() != null && (f.sign() < 0 ? b.slant().low() : b.slant().high()) != 0) continue;
            if (f.axis() == b.axis()) {
                double ew = Math.max(0.5, Math.min(4.0, b.axis() == 0 ? a.z1() - a.z0() : a.x1() - a.x0()));
                double eh = Math.max(0.5, Math.min(4.0, b.axis() == 1 ? a.z1() - a.z0() : a.y1() - a.y0()));
                faces.put(f, new Face(texture, new ModelBox.Uv(0, 0, (float) ew, (float) eh), 0, false));
                continue;
            }
            // The stripe of the jacket runs along the cable without clamping to 0-width above y=16 or below 0.
            boolean spin = b.axis() == 1 || b.axis() == 2 && f.axis() == 1;
            faces.put(f, new Face(texture, new ModelBox.Uv((float) u0, 0, (float) u1, 4), spin ? 90 : 0, false));
        }
        return new ModelBox(a.x0(), a.y0(), a.z0(), a.x1(), a.y1(), a.z1(), b.turn(), b.slant(), faces);
    }

    /** The three sizes of socket, by the cable that goes in. Half widths and depths in sixteenths of a block. */
    private enum Socket {
        SMALL(1.5, 1.35, .5, .2, .8, .3), MEDIUM(1.9, 1.55, .7, .25, 1.0, .35), LARGE(3.0, 2.6, .9, .3, 1.9, .45);
        final double rim, hole, deep, back, contacts, row;
        Socket(double rim, double hole, double deep, double back, double contacts, double row) {
            this.rim = rim; this.hole = hole; this.deep = deep; this.back = back; this.contacts = contacts; this.row = row;
        }
        static Socket of(CableType type) { return type == CableType.HEAVY ? LARGE : type == CableType.POWER ? MEDIUM : SMALL; }
    }
    private record Plug(double[] at, Socket size) {}

    /**
     * The socket that each plug goes into, on the face of whatever is there: a collar of its own, as wide as its cable needs and
     * closed all round, so that it also looks right on something narrower than itself.
     *
     * @param seated says whether the thing on a side has a socket of its own, which a plug that reaches into it needs no collar for
     */
    static void sockets(List<Strand> strands, Predicate<Side> seated, List<ModelBox> out) {
        Map<Way, List<Plug>> plugs = new LinkedHashMap<>();
        for (Strand s : strands) for (Way w : s.ways()) if (w.plug() && !(w.stop() < 0 && seated.test(w.side()))) {
            plugs.computeIfAbsent(w, k -> new ArrayList<>()).add(new Plug(Places.point(s.place()), Socket.of(s.type())));
        }
        plugs.forEach((way, all) -> { for (Plug p : all) collar(way, p, all, out); });
    }

    private static void collar(Way way, Plug p, List<Plug> all, List<ModelBox> out) {
        Side side = way.side();
        Socket size = p.size();
        int axis = side.axis(), u = (axis + 1) % 3, v = (axis + 2) % 3;
        double[] low = new double[3], high = new double[3];
        for (int q : new int[] {u, v}) { low[q] = p.at()[q] - size.rim; high[q] = p.at()[q] + size.rim; }
        // Two collars that would cut into each other end half way between their plugs.
        for (Plug o : all) {
            if (o == p || Math.abs(o.at()[u] - p.at()[u]) >= size.rim + o.size().rim || Math.abs(o.at()[v] - p.at()[v]) >= size.rim + o.size().rim) continue;
            for (int q : new int[] {u, v}) {
                double mid = (o.at()[q] + p.at()[q]) / 2;
                if (o.at()[q] > p.at()[q]) high[q] = Math.min(high[q], mid); else if (o.at()[q] < p.at()[q]) low[q] = Math.max(low[q], mid);
            }
        }
        double wall = side.sign() > 0 ? 16 - way.stop() : way.stop(), floor = wall - side.sign() * size.back, front = wall - side.sign() * size.deep;
        Face steel = new Face(RIM_TEXTURE);
        Map<Side, Face> back = ModelBox.all(steel);
        back.put(side.opposite(), new Face("block/part/dark", new ModelBox.Uv(4, 4, 8, 8), 0, false));
        out.add(slab(low, high, axis, wall, floor, back));
        // The hole is as wide as the plug needs, or as the collar where a neighbour has cut it short.
        double[] in = low.clone(), to = high.clone();
        for (int q : new int[] {u, v}) { in[q] = Math.max(low[q], p.at()[q] - size.hole); to[q] = Math.min(high[q], p.at()[q] + size.hole); }
        Map<Side, Face> rim = ModelBox.all(steel);
        rim.remove(side);
        for (int end = 0; end < 2; end++) {
            // Two walls run the whole width, the other two stand between them.
            double[] a = low.clone(), b = high.clone();
            if (end == 0) b[u] = in[u]; else a[u] = to[u];
            if (b[u] - a[u] > THIN) out.add(slab(a, b, axis, floor, front, rim));
            a = in.clone(); b = to.clone();
            if (end == 0) { a[v] = low[v]; b[v] = in[v]; } else { a[v] = to[v]; b[v] = high[v]; }
            if (b[v] - a[v] > THIN) out.add(slab(a, b, axis, floor, front, rim));
        }
        // A row of contacts along the foot of the hole.
        int foot = axis == 1 ? 2 : 1, row = 3 - foot - axis;
        double[] a = new double[3], b = new double[3];
        a[row] = Math.max(in[row], p.at()[row] - size.contacts); b[row] = Math.min(to[row], p.at()[row] + size.contacts);
        if (foot == 1) { a[foot] = in[foot] + .1; b[foot] = a[foot] + size.row; } else { b[foot] = to[foot] - .1; a[foot] = b[foot] - size.row; }
        double lies = floor - side.sign() * .02;
        out.add(slab(a, b, axis, lies, lies, Map.of(side.opposite(), new Face("block/part/gold", new ModelBox.Uv(0, 0, (float) (b[row] - a[row]), (float) (b[foot] - a[foot])), 0, false))));
    }
    /** Walls thinner than this are left out: they would only flicker. */
    private static final double THIN = .05;

    /** A box between two depths along one axis, with the given corners across it. */
    private static ModelBox slab(double[] low, double[] high, int axis, double from, double to, Map<Side, Face> faces) {
        double[] a = low.clone(), b = high.clone();
        a[axis] = Math.min(from, to); b[axis] = Math.max(from, to);
        return new ModelBox(a[0], a[1], a[2], b[0], b[1], b[2], null, faces);
    }

    /** A sleeve round every place where cables are joined. It covers all their ends, which may lie in different places of the bundle. */
    static void joints(List<Strand> strands, List<ModelBox> out) {
        Map<Long, List<Strand>> joined = new LinkedHashMap<>();
        for (Strand s : strands) if (s.joint() != 0) joined.computeIfAbsent(s.joint(), k -> new ArrayList<>()).add(s);
        joined.values().forEach(ends -> {
            double[] low = {16, 16, 16}, high = {0, 0, 0};
            for (Strand s : ends) for (int q = 0; q < 3; q++) {
                double at = Places.point(s.place())[q], more = s.type().radius + SLEEVE;
                low[q] = Math.min(low[q], at - more);
                high[q] = Math.max(high[q], at + more);
            }
            out.add(ModelBox.of(low[0], low[1], low[2], high[0], high[1], high[2], "block/part/boot"));
        });
    }
    private static final double SLEEVE = .7;

    /** Dark iron, as the sockets drawn on the blocks have. */
    public static final String RIM_TEXTURE = "block/part/steel";

    /** Ties two or more cables together where they all run straight the same way. */
    static void strap(List<Strand> strands, BlockPos pos, List<ModelBox> out) {
        if (strands.size() < 2 || (pos.getX() + pos.getY() + pos.getZ()) % 2 != 0) return;
        int axis = -1;
        for (Strand s : strands) {
            if (s.ways().size() != 2 || s.ways().get(0).plug() || s.ways().get(1).plug() || s.ways().get(0).side().opposite() != s.ways().get(1).side()) return;
            int own = s.ways().getFirst().side().axis();
            if (axis >= 0 && own != axis) return;
            axis = own;
        }
        for (Box b : Curve.strap(strands.stream().map(Strand::place).toList(), axis)) {
            Aabb a = b.box();
            out.add(ModelBox.of(a.x0(), a.y0(), a.z0(), a.x1(), a.y1(), a.z1(), "block/part/rubber"));
        }
    }
}
