package dev.siliconics.cable;

import dev.siliconics.block.ModelBox;
import dev.siliconics.block.ModelBox.Face;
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
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;

/** Textures of cables. */
public final class StrandLook {
    private StrandLook() {}

    public static String texture(CableType type, int colour) {
        return "block/part/strand_" + (colour < 0 ? type.id : "dyed_" + DyeColor.byId(colour).getName());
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

    /**
     * The sockets that plugs go into, on the face of whatever is there. Plugs side by side share one, because they sit too close
     * together for a rim each.
     */
    static void sockets(List<Strand> strands, List<ModelBox> out) {
        Map<Way, List<double[]>> plugs = new LinkedHashMap<>();
        Map<Way, Double> extra = new LinkedHashMap<>();
        for (Strand s : strands) for (Way w : s.ways()) if (w.plug()) {
            plugs.computeIfAbsent(w, k -> new ArrayList<>()).add(Places.point(s.place()));
            extra.merge(w, Math.max(0, s.type().radius - CableType.POWER.radius), Math::max);
        }
        plugs.forEach((way, points) -> {
            Side side = way.side();
            double[] low = {16, 16, 16}, high = {0, 0, 0};
            for (double[] p : points) for (int q = 0; q < 3; q++) { low[q] = Math.min(low[q], p[q]); high[q] = Math.max(high[q], p[q]); }
            double wide = extra.get(way), hole = HOLE + wide;
            double wall = side.sign() > 0 ? 16 - way.stop() : way.stop();
            Map<Side, Face> rim = ModelBox.all(new Face(RIM_TEXTURE));
            rim.remove(side);
            out.add(layer(low, high, side, RIM + wide, wall, wall - side.sign() * THICK, rim));
            double front = wall - side.sign() * (THICK + .02);
            out.add(layer(low, high, side, hole, front, front, Map.of(side.opposite(), new Face("block/part/dark", new ModelBox.Uv(4, 4, 8, 8), 0, false))));
            // A row of contacts along the foot of the hole.
            int foot = side.axis() == 1 ? 2 : 1;
            if (foot == 1) high[1] = low[1] -= hole - .35; else low[2] = high[2] += hole - .35;
            double[] a = low.clone(), b = high.clone();
            a[foot] -= .2; b[foot] += .2;
            int row = 3 - foot - side.axis();
            a[row] -= hole - .5; b[row] += hole - .5;
            out.add(layer(a, b, side, 0, front - side.sign() * .02, front - side.sign() * .02, Map.of(side.opposite(), new Face("block/part/gold", new ModelBox.Uv(0, 0, 2, 2), 0, false))));
        });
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
    private static final double RIM = 2.5, HOLE = 2, THICK = .4;

    /** A box against a side, from one depth to another and {@code more} wider all round than the space between the two corners. */
    private static ModelBox layer(double[] low, double[] high, Side side, double more, double from, double to, Map<Side, Face> faces) {
        double[] a = new double[3], b = new double[3];
        for (int q = 0; q < 3; q++) {
            a[q] = q == side.axis() ? Math.min(from, to) : low[q] - more;
            b[q] = q == side.axis() ? Math.max(from, to) : high[q] + more;
        }
        return new ModelBox(a[0], a[1], a[2], b[0], b[1], b[2], null, faces);
    }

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
