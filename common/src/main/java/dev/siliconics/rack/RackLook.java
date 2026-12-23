package dev.siliconics.rack;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.block.ModelBox;
import dev.siliconics.cable.PartLook;
import dev.siliconics.cable.StrandLook;
import dev.siliconics.core.Side;
import dev.siliconics.core.cable.Box;
import dev.siliconics.core.cable.Curve;
import dev.siliconics.core.cable.Slant;
import dev.siliconics.core.cable.Turn;
import dev.siliconics.nas.Nas.Light;
import dev.siliconics.nas.NasLook;
import dev.siliconics.network.GraphCodecs;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.core.Direction;

/**
 * What one unit looks like from outside, and the boxes a rack is drawn from. Heights are in sixteenths of a block above the
 * floor of the lower half, so the whole rack is 32 high.
 *
 * @param at    the highest rack unit it takes, 0 at the top
 * @param light 0 dark, 1 green, 2 amber, 3 red
 * @param bays  the lamp of each drive bay or group of ports; empty for a unit without any
 * @param bars  for a battery, how many of its three lights are lit, and -1 for anything else
 * @param ports how many sockets for leads its back shows
 */
public record RackLook(UnitType type, int at, int light, int bars, int ports, List<Light> bays) {
    static final Codec<RackLook> CODEC = RecordCodecBuilder.create(i -> i.group(
            GraphCodecs.names(UnitType.class).fieldOf("type").forGetter(RackLook::type), Codec.INT.fieldOf("at").forGetter(RackLook::at),
            Codec.INT.optionalFieldOf("light", 0).forGetter(RackLook::light), Codec.INT.optionalFieldOf("bars", -1).forGetter(RackLook::bars),
            Codec.INT.optionalFieldOf("ports", 0).forGetter(RackLook::ports), NasLook.LIGHTS.optionalFieldOf("bays", List.of()).forGetter(RackLook::bays)).apply(i, RackLook::new));

    /** A lead between two places. A place is the {@code at} of a unit, or {@link RackEntity#SOCKET}. */
    public record Lead(int from, int to, boolean fibre) {
        static final Codec<Lead> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("from").forGetter(Lead::from),
                Codec.INT.fieldOf("to").forGetter(Lead::to),
                Codec.BOOL.optionalFieldOf("fibre", false).forGetter(Lead::fibre)).apply(i, Lead::new));
    }

    /** Height of the highest unit's top edge, of one rack unit, and of the lowest unit's bottom edge. The sockets of the rack are under that. */
    public static final double TOP = 31, UNIT = 2.25, FOOT = TOP - RackEntity.UNITS * UNIT;
    /** The most sockets one unit shows. More ports share them. */
    static final int SOCKETS = 8;
    private static final String[] LEDS = {"led_off", "led_green", "led_amber", "led_red"};

    static List<ModelBox> boxes(List<RackLook> looks, List<Lead> leads, Direction facing, boolean upper) {
        double floor = upper ? 16 : 0;
        List<ModelBox> out = new ArrayList<>();
        for (double x : new double[] {0, 14.5}) for (double z : new double[] {0, 14.5}) box(out, floor, x, 1, z, x + 1.5, 31, z + 1.5, all(FRAME));
        // The casing: its sides and back, and the dark inside that shows between the units. It ends just inside the floor and the lid,
        // because two faces at one height flicker.
        // It stops short of the back, where the leads lie between two side panels.
        Map<Side, ModelBox.Face> casing = faces("block/rack_side", Side.NORTH, "block/part/dark");
        casing.put(Side.SOUTH, new ModelBox.Face("block/part/dark"));
        box(out, floor, 0.5, 0.9, 1.6, 15.5, 31.1, BACK - 0.5, casing);
        for (double x : new double[] {0.5, 14.6}) box(out, floor, x, 0.95, BACK - 0.5, x + 0.9, 31.05, 15.4, all("block/rack_side"));
        entries(out, floor);
        foot(out, floor);
        box(out, floor, 0, 0, 0, 16, 1, 16, faces(FRAME, Side.DOWN, "block/machine_top"));
        box(out, floor, 0, 31, 0, 16, 32, 16, faces(FRAME, Side.UP, "block/machine_top"));
        List<Laid> laid = lay(leads, looks);
        sockets(out, floor, columns(laid, RackEntity.SOCKET, SOCKETS), row(RackEntity.SOCKET, 1));
        for (RackLook look : looks) look.add(out, floor, columns(laid, look.at, look.ports), laid);
        List<Double> powered = powered(looks);
        for (double y : powered) if (y != row(RackEntity.SOCKET, 1)) inlet(out, floor, y);
        for (Laid l : laid) plugs(out, floor, socket(l.column), l.top, l.bottom);
        for (int i = 1; i < powered.size(); i++) plugs(out, floor, POWERED[i % 2], powered.get(i - 1), powered.get(i));
        Side to = Side.ALL[facing.ordinal()];
        List<ModelBox> turned = new ArrayList<>(out.stream().map(b -> PartLook.turn(b, to)).toList());
        for (Laid l : laid) wire(turned, floor, socket(l.column), depth(l.layer), l.top, l.bottom, l.jacket, to);
        for (int i = 1; i < powered.size(); i++) wire(turned, floor, POWERED[i % 2], depth(0), powered.get(i - 1), powered.get(i), POWER, to);
        return List.copyOf(turned);
    }

    private void add(List<ModelBox> out, double floor, List<Integer> columns, List<Laid> laid) {
        double top = TOP - at * UNIT, bottom = top - type.height * UNIT;
        double from = Math.max(bottom, floor), to = Math.min(top, floor + 16);
        if (to <= from) return;
        double tall = top - bottom;
        // A unit that spans both halves shows its own slice of the picture in each.
        float v0 = (float) ((top - to) / tall * rows() / 2), v1 = (float) ((top - from) / tall * rows() / 2);
        // A small gap keeps one unit apart from the next.
        double low = from == bottom ? from + 0.3 : from;
        Map<Side, ModelBox.Face> front = all(BODY);
        front.put(Side.NORTH, new ModelBox.Face("block/part/" + type.front, new ModelBox.Uv(0, v0, WIDE, v1), 0, false));
        out.add(new ModelBox(1.5, low - floor, FRONT, 14.5, to - floor, 2, null, front));
        if (type.height > 1) handles(out, floor, top, tall);
        Map<Side, ModelBox.Face> back = all(BODY);
        // The back shows the same picture, because that is how a player who plugs cables in there tells the units apart.
        back.put(Side.SOUTH, new ModelBox.Face("block/part/" + type.front, new ModelBox.Uv(0, v0, WIDE, v1), 0, false));
        out.add(new ModelBox(1.5, low - floor, BACK - 0.7, 14.5, to - floor, BACK, null, back));
        if (type == UnitType.PATCH_PANEL) panel(out, low - floor, to - floor, v0, v1, laid);
        if (ports > 0) sockets(out, floor, columns, row(at, type.height));
        // The lamp sits in the second row of the picture, and in the two rows from there on in a taller unit.
        double lamp = (type.height == 1 ? 1 : 2) * row(tall), middle = top - (bars >= 0 ? 4 : type.height == 1 ? 1.5 : 2) * row(tall);
        bays(out, floor, top, row(tall));
        for (int i = 0; i < (bars < 0 ? 1 : 3); i++) {
            int lit = bars < 0 || i < bars ? light : bars == 0 && i == 0 ? 3 : 0;
            if (type != UnitType.PATCH_PANEL || light > 0) lamp(out, floor, bars < 0 ? 3 : 5 + 3 * i, bars < 0 && type.height > 1 ? 1 : 2, middle, lamp, FRONT, "block/part/" + LEDS[lit], lit > 0);
        }
    }

    // ------------------------------------------------------------------ the back
    /** Where the backs of the units stand, how far the sockets stand out from them, and the first socket and the step to the next. */
    private static final double BACK = 13.9, PROUD = 0.15, FIRST = 5.2, NEXT = 0.95;
    private static final String NETWORK = "block/part/strand_dyed_cyan", POWER = "block/part/strand_dyed_orange";
    /** The height of the sockets of a unit: the middle of its lowest rack unit. */
    private static double row(int at, int height) { return at == RackEntity.SOCKET ? 2.5 : TOP - (at + height - 0.5) * UNIT + 0.15; }
    private static double socket(int column) { return FIRST + column * NEXT; }

    private static void sockets(List<ModelBox> out, double floor, List<Integer> columns, double y) {
        box(out, floor, socket(columns.getFirst()) - 0.6, y - 0.6, BACK - 0.1, socket(columns.getLast()) + 0.6, y + 0.6, BACK + PROUD, all(StrandLook.RIM_TEXTURE));
        for (int i : columns) {
            box(out, floor, socket(i) - 0.36, y - 0.4, BACK, socket(i) + 0.36, y + 0.4, BACK + PROUD + 0.03, all("block/part/dark"));
            box(out, floor, socket(i) - 0.24, y - 0.35, BACK + 0.02, socket(i) + 0.24, y - 0.2, BACK + PROUD + 0.06, all("block/part/gold"));
        }
    }

    /** The sockets of the rack itself, under the units, with the colours of the two entries in the casing. */
    private static void foot(List<ModelBox> out, double floor) {
        box(out, floor, 1.45, 0.85, 0.9, 14.55, FOOT - 0.2, 2, all(BODY));
        box(out, floor, 1.45, 0.85, BACK - 0.7, 14.55, FOOT - 0.2, BACK, all(FRAME));
        box(out, floor, 2.2, 1.9, BACK - 0.1, 4, 3.1, BACK + PROUD, all(NETWORK));
        inlet(out, floor, row(RackEntity.SOCKET, 1));
    }

    /** A plate in each half of both sides where thick cables go in: power below, network above. Any of the places in a bundle lands on it. */
    private static void entries(List<ModelBox> out, double floor) {
        for (int half = 0; half < 2; half++) for (int side = 0; side < 2; side++) {
            double y = half * 16;
            String entry = "block/part/rack_entry", bar = half == 0 ? "block/part/bar_orange" : "block/part/bar_teal";
            plate(out, floor, side, 0.3, y + 2, 2, y + 14, 14, entry);
            for (double end : new double[] {2, 13}) {
                plate(out, floor, side, 0.15, y + end, 2, y + end + 1, 14, entry);
                plate(out, floor, side, 0.15, y + 3, end, y + 13, end + 1, entry);
                plate(out, floor, side, 0.1, y + end + 0.1, 4, y + end + 0.9, 12, bar);
            }
        }
    }
    private static void plate(List<ModelBox> out, double floor, int side, double x, double y0, double z0, double y1, double z1, String texture) {
        box(out, floor, side == 0 ? x : 15 + x / 2, y0, z0, side == 0 ? 1 - x / 2 : 16 - x, y1, z1, all(texture));
    }

    /** Only the patch panel takes thick cables, so only its back reaches as far as they do. It is open where leads hang past it. */
    private void panel(List<ModelBox> out, double low, double high, float v0, float v1, List<Laid> laid) {
        double y = row(at, type.height), from = 1.5;
        List<Double> gaps = new ArrayList<>();
        laid.stream().filter(l -> l.bottom <= y && l.top >= y).mapToInt(Laid::column).distinct().sorted().forEach(c -> gaps.add(socket(c)));
        gaps.add(14.5 + SLOT);
        for (double gap : gaps) {
            double to = Math.min(gap - SLOT, INLET);
            if (to - from > 0.1) {
                Map<Side, ModelBox.Face> faces = all(BODY);
                faces.put(Side.SOUTH, new ModelBox.Face("block/part/" + type.front, new ModelBox.Uv((float) (from - 1.5), v0, (float) (to - 1.5), v1), 0, false));
                out.add(new ModelBox(from, low, BACK, to, high, 15.9, null, faces));
            }
            from = gap + SLOT;
        }
    }

    /** Where the orange power sockets begin, and the two columns that their leads take in turn, so that each leads on from the one above. */
    private static final double INLET = 12.7, SLOT = 0.4;
    private static final double[] POWERED = {13.15, 13.85};

    /** The heights of everything that the power strip feeds, from the top down to the rack's own socket. */
    private static List<Double> powered(List<RackLook> looks) {
        if (looks.stream().noneMatch(l -> l.type == UnitType.POWER_STRIP)) return List.of();
        List<Double> out = new ArrayList<>(List.of(row(RackEntity.SOCKET, 1)));
        for (RackLook look : looks) if (look.type != UnitType.PATCH_PANEL) out.add(row(look.at, look.type.height));
        out.sort(java.util.Comparator.reverseOrder());
        return out;
    }
    private static void inlet(List<ModelBox> out, double floor, double y) {
        box(out, floor, INLET, y - 0.55, BACK - 0.1, 14.3, y + 0.55, BACK + PROUD, all(POWER));
        for (double x : POWERED) box(out, floor, x - 0.27, y - 0.38, BACK, x + 0.27, y + 0.38, BACK + PROUD + 0.03, all("block/part/dark"));
    }

    /** Jackets of leads, in turn, so that one can be told from the next. Orange is kept for power. */
    private static final String[] JACKETS = {"light_blue", "yellow", "red", "lime", "purple", "pink", "white"};

    /**
     * A lead as it hangs: straight down one column of sockets, so that no lead ever crosses another.
     *
     * @param layer how far out it hangs. Only a rack with more leads side by side than there are columns needs more than the first
     */
    private record Laid(Lead lead, int column, int layer, double top, double bottom, String jacket) {}

    /** How far apart the layers are, how thick a lead is, and how tight it bends. */
    private static final double LAYER = 0.5, THIN = 0.2, BEND = 0.55;
    private static final int LAYERS = 3;

    /** Gives every lead a column that is free the whole way between its two units. */
    private static List<Laid> lay(List<Lead> leads, List<RackLook> looks) {
        List<Laid> out = new ArrayList<>();
        for (int i = 0; i < leads.size(); i++) {
            Lead lead = leads.get(i);
            double a = row(lead.from, looks), b = row(lead.to, looks), top = Math.max(a, b), bottom = Math.min(a, b);
            int place = 0;
            while (place < SOCKETS * LAYERS && !free(out, place % SOCKETS, place / SOCKETS, top, bottom)) place++;
            // With every place taken, one more lead lies over the others.
            if (place == SOCKETS * LAYERS) place = i % place;
            out.add(new Laid(lead, place % SOCKETS, place / SOCKETS, top, bottom, "block/part/strand_" + (lead.fibre ? "fibre" : "dyed_" + JACKETS[i % JACKETS.length])));
        }
        return out;
    }
    private static boolean free(List<Laid> taken, int column, int layer, double top, double bottom) {
        for (Laid l : taken) if (l.column == column) {
            if (l.layer == layer && l.bottom <= top && l.top >= bottom) return false;
            // The ends of a lead further out would go through one that passes in front of their sockets.
            if (l.layer < layer && (l.bottom < top && l.top > top || l.bottom < bottom && l.top > bottom)) return false;
        }
        return true;
    }
    private static double row(int at, List<RackLook> looks) {
        for (RackLook look : looks) if (look.at == at) return row(at, look.type.height);
        return row(at, 1);
    }

    /** The columns where a unit shows its sockets. One with few of them shows them where its leads hang. */
    private static List<Integer> columns(List<Laid> laid, int at, int ports) {
        TreeSet<Integer> out = new TreeSet<>();
        for (Laid l : laid) if (l.lead.from == at || l.lead.to == at) out.add(l.column);
        for (int i = 0; i < SOCKETS && out.size() < ports; i++) out.add(i);
        return List.copyOf(out);
    }

    private static double depth(int layer) { return BACK + 1 + layer * LAYER; }

    private static void plugs(List<ModelBox> out, double floor, double x, double top, double bottom) {
        for (double y : new double[] {top, bottom}) box(out, floor, x - 0.28, y - 0.28, BACK + 0.1, x + 0.28, y + 0.28, BACK + 0.45, all("block/part/boot"));
    }

    /** A lead comes straight out of its socket, curves round, hangs down and curves back in. It is drawn where the rack has been turned to. */
    private static void wire(List<ModelBox> out, double floor, double x, double z, double top, double bottom, String jacket, Side to) {
        double middle = (top + bottom) / 2;
        Side in = PartLook.turn(Side.NORTH, to);
        double[] socket = PartLook.point(x, 0, BACK + 0.4, to);
        for (boolean down : new boolean[] {true, false}) {
            double[] corner = PartLook.point(x, down ? top : bottom, z, to);
            for (Box piece : Curve.corner(corner, in, socket[in.axis()], down ? Side.DOWN : Side.UP, middle, BEND, THIN)) half(out, floor, StrandLook.jacket(piece, jacket));
        }
    }
    /** Adds the part of a piece of lead that lies in one half of the rack. A piece of a bend goes whole to the half its middle is in. */
    private static void half(List<ModelBox> out, double floor, ModelBox b) {
        if (b.turn() != null) {
            double middle = (b.y0() + b.y1()) / 2;
            if (middle < floor || middle >= floor + 16) return;
            var t = b.turn();
            var s = b.slant();
            out.add(new ModelBox(b.x0(), b.y0() - floor, b.z0(), b.x1(), b.y1() - floor, b.z1(), new Turn(t.axis(), t.degrees(), t.ox(), t.oy() - floor, t.oz()),
                    s == null || s.across() != 1 ? s : new Slant(s.axis(), s.across(), s.middle() - floor, s.low(), s.high()), b.faces()));
            return;
        }
        double from = Math.max(b.y0(), floor), to = Math.min(b.y1(), floor + 16);
        if (to <= from) return;
        Slant s = b.slant();
        if (s != null && s.axis() == 1) s = new Slant(1, s.across(), s.middle(), from > b.y0() ? 0 : s.low(), to < b.y1() ? 0 : s.high());
        else if (s != null && s.across() == 1) s = new Slant(s.axis(), 1, s.middle() - floor, s.low(), s.high());
        out.add(new ModelBox(b.x0(), from - floor, b.z0(), b.x1(), to - floor, b.z1(), null, s, b.faces()));
    }

    // ------------------------------------------------------------------ the front
    /** Where the fronts stand, and the width of one pixel of their pictures. */
    private static final double FRONT = 0.6, LEFT = 1.5, PIXEL = 0.5;
    /** How much of the texture a front takes across: 26 of its 32 pixels. */
    private static final float WIDE = 13;
    /** The steel of the posts, the lid and the floor, and that of the units and the panel under them. */
    private static final String FRAME = "block/part/rack_frame", BODY = "block/part/rack_foot";
    /** How many rows of pixels the picture of a front has, so that they come out nearly square. */
    private int rows() { return type.height == 1 ? 4 : type.height == 2 ? 8 : 13; }
    /** The height of one of them. A unit is drawn a little short of its place, to keep it apart from the next. */
    private double row(double tall) { return (tall - 0.3) / rows(); }

    /** A bar to pull a tall unit out by, on the plate at each of its ends. */
    private void handles(List<ModelBox> out, double floor, double top, double tall) {
        double row = row(tall), high = top - 2.5 * row, low = top - (rows() - 2.5) * row;
        for (double x : new double[] {LEFT + 0.25, 16 - LEFT - 0.75}) {
            box(out, floor, x, low, FRONT - 0.45, x + 0.5, high, FRONT - 0.2, all("block/part/steel"));
            for (double y : new double[] {low, high - 0.4}) box(out, floor, x, y, FRONT - 0.2, x + 0.5, y + 0.4, FRONT, all("block/part/steel"));
        }
    }

    /** A tray with a lamp for each drive, and a lamp alone over each port. Places are in pixels of the front pictures, as tools/build_all_blocks.py draws them. */
    private void bays(List<ModelBox> out, double floor, double top, double row) {
        if (bays.isEmpty()) return;
        if (type.ports()) {
            for (int i = 0; i < bays.size(); i++) {
                if (bays.get(i) != Light.EMPTY) lamp(out, floor, 6 + 3 * i, 2, top - row * 0.5, row * 0.7, FRONT, NasLook.lamp(bays.get(i), light > 0, at * 5 + i), light > 0);
            }
            return;
        }
        boolean server = type == UnitType.SERVER;
        int rows = server ? 1 : bays.size() / 4, columns = bays.size() / rows;
        double left = server ? 12 : 4, wide = (24 - left) / columns, step = row * (rows() - 2) / rows, gap = 0.12;
        for (int i = 0; i < bays.size(); i++) {
            if (bays.get(i) == Light.EMPTY) continue;
            double x = left + i % columns * wide, y = top - row - i / columns * step, z = FRONT - 0.1;
            Map<Side, ModelBox.Face> tray = all("block/part/drive_tray");
            tray.put(Side.NORTH, new ModelBox.Face("block/part/drive_tray", new ModelBox.Uv(0, 0, 16, 16), 0, false));
            box(out, floor, 16 - LEFT - (x + wide) * PIXEL + gap, y - step + gap, z, 16 - LEFT - x * PIXEL - gap, y - gap, FRONT, tray);
            double size = Math.min(0.5, step / 3);
            lamp(out, floor, x + wide - (gap * 2 + size) / PIXEL, size / PIXEL, y - gap * 1.6 - size / 2, size, z, NasLook.lamp(bays.get(i), light > 0, at * 5 + i), light > 0);
        }
    }

    /** A lamp on the front. Seen from the front, the left end of the rack is at high x. Across is in pixels, the rest in sixteenths. */
    private static void lamp(List<ModelBox> out, double floor, double left, double wide, double y, double tall, double z, String texture, boolean glow) {
        if (y - floor < 0 || y - floor >= 16) return;
        double x = 16 - LEFT - left * PIXEL;
        out.add(ModelBox.lamp(x - wide * PIXEL, y - tall / 2 - floor, x, y + tall / 2 - floor, z, Side.NORTH, texture, glow));
    }

    private static Map<Side, ModelBox.Face> all(String texture) { return new EnumMap<>(ModelBox.all(new ModelBox.Face(texture))); }
    private static Map<Side, ModelBox.Face> faces(String texture, Side one, String other) {
        Map<Side, ModelBox.Face> map = all(texture);
        map.put(one, new ModelBox.Face(other));
        return map;
    }
    /** Adds the part of a box that lies in one half of the rack. */
    private static void box(List<ModelBox> out, double floor, double x0, double y0, double z0, double x1, double y1, double z1, Map<Side, ModelBox.Face> faces) {
        double from = Math.max(y0, floor), to = Math.min(y1, floor + 16);
        if (to > from) out.add(new ModelBox(x0, from - floor, z0, x1, to - floor, z1, null, faces));
    }
}
