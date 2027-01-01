package dev.siliconics.client;

import dev.siliconics.core.Seq;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CableItem;
import dev.siliconics.cable.Cables;
import dev.siliconics.cable.LayState;
import dev.siliconics.cable.Laying;
import dev.siliconics.cable.Strand;
import dev.siliconics.client.ui.Theme;
import dev.siliconics.core.CableType;
import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import dev.siliconics.core.cable.Aabb;
import dev.siliconics.core.cable.Box;
import dev.siliconics.core.cable.Curve;
import dev.siliconics.core.cable.Look;
import dev.siliconics.core.cable.Route;
import dev.siliconics.core.cable.Turn;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.RunInfo;
import dev.siliconics.rack.LeadItem;
import dev.siliconics.rack.RackEntity;
import dev.siliconics.rack.RackTopEntity;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import dev.siliconics.mc.GizmoStyle;
import dev.siliconics.mc.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Shows where a cable being laid will go, and lights up the whole run a player looks at. */
final class CableOverlay {
    private static final int GOOD = 0xD0FFFFFF, BAD = 0xE0E0605A, RUN = 0xC05AA9E6;
    /** How many blocks of a run are followed. Further pieces are too far away to matter. */
    private static final int FOLLOW = 400;

    private record Asked(LayState state, CableType type) {}
    private static @Nullable Asked asked;
    private static Laying.@Nullable Result answer;
    private static int age;
    /** When the next search may start. A long way takes a while to work out, and the game needs most of the time for itself. */
    private static long rest = System.nanoTime();
    private static final int REST = 9;
    /** What the server last refused, and how many ticks it stays up. */
    private static @Nullable Component warning;
    private static int warned;
    private static final int WARNING_TICKS = 80;

    private CableOverlay() {}

    static void warn(String problem) {
        warning = Laying.text(problem).copy().withStyle(s -> s.withColor(Theme.BAD));
        warned = WARNING_TICKS;
    }

    /** Writes the line above the hotbar, with a warning in front of it while there is one. Null for a warning alone. */
    private static void say(Minecraft mc, @Nullable Component line) {
        Component shown = warned <= 0 || warning == null ? line : line == null || line.getString().contains(warning.getString()) ? warning : warning.copy().append(Component.literal("  ").append(line).withStyle(s -> s.withColor(Theme.TEXT)));
        if (shown != null) mc.gui.setOverlayMessage(shown, false);
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (warned > 0) { say(mc, null); warned--; }
        if (mc.player == null || mc.level == null || mc.options.hideGui) return;
        ItemStack held = mc.player.getMainHandItem();
        if (!(held.getItem() instanceof CableItem || held.getItem() instanceof LeadItem)) held = mc.player.getOffhandItem();
        LayState laying = held.getItem() instanceof CableItem ? held.get(Cables.LAYING.get()) : null;
        BlockHitResult hit = mc.hitResult instanceof BlockHitResult b && b.getType() == BlockHitResult.Type.BLOCK ? b : null;
        if (held.getItem() instanceof LeadItem) { lead(mc, held, hit); return; }
        if (held.getItem() instanceof CableItem cable) {
            String refused = hit == null ? null : CableItem.refused(mc.level, hit.getBlockPos(), hit.getDirection(), hit.getLocation().y - hit.getBlockPos().getY(), held);
            if (refused != null) { say(mc, Component.translatable(refused)); return; }
            LayState.Point p = hit == null ? null : CableItem.point(mc.level, mc.player, hit.getBlockPos(), hit.getDirection(), hit.getLocation().y - hit.getBlockPos().getY(), held);
            if (p != null) box(mc, p);
            if (laying != null && laying.level().equals(mc.level.dimension())) {
                if (p != null && !p.equals(Seq.last(laying.points()))) preview(mc, laying.with(p), cable.type, held);
                else if (laying.points().size() > 1) preview(mc, laying, cable.type, held);
                else {
                    socket(laying.points().get(0), GOOD);
                    if (warned <= 0) say(mc, Component.translatable("siliconics.lay.stop"));
                }
                return;
            }
            if (p != null && p.ends()) {
                socket(p, GOOD);
                Component reached = reach(mc, p);
                if (reached != null) say(mc, reached);
            }
        }
        if (hit != null && mc.level.getBlockEntity(hit.getBlockPos()) instanceof CableEntity c) {
            CableEntity.Target t = c.target(mc.player);
            if (t != null && t.strand() != null) follow(mc, hit.getBlockPos(), t.strand().run());
        }
    }

    /** Outlines the unit a rack lead would plug into, and the one it comes from. */
    private static void lead(Minecraft mc, ItemStack held, @Nullable BlockHitResult hit) {
        if (hit == null || !(mc.level.getBlockEntity(hit.getBlockPos()) instanceof DeviceHost host)) return;
        BlockPos pos = hit.getBlockPos();
        if (!(mc.level.getBlockEntity(host instanceof RackTopEntity ? pos.below() : pos) instanceof RackEntity rack)) return;
        double y = hit.getLocation().y - pos.getY();
        AABB part = host.portBox(hit.getDirection(), y);
        LeadItem.Started from = LeadItem.started(held, rack);
        if (from != null) Gizmos.cuboid(rack.placeBox(from.place()).move(rack.getBlockPos()).inflate(0.01), GizmoStyle.stroke(RUN, 3));
        if (part == null) { say(mc, Component.translatable("siliconics.lead.side")); return; }
        Gizmos.cuboid(part.move(pos).inflate(0.012), GizmoStyle.stroke(GOOD, 3));
        Component name = host.portName(hit.getDirection(), y);
        if (from == null) say(mc, name);
        else say(mc, Component.translatable("siliconics.lead.to", rack.placeName(from.place()), name));
    }

    private static void preview(Minecraft mc, LayState state, CableType type, ItemStack held) {
        Asked now = new Asked(state, type);
        long began = System.nanoTime();
        if ((!Objects.equals(now, asked) || age++ > 20) && began - rest >= 0) {
            asked = now;
            age = 0;
            answer = Laying.route(mc.level, type, state, false);
            long end = System.nanoTime();
            rest = end + REST * (end - began);
        }
        String problem = answer.problem();
        Route route = answer.route();
        if (route != null && problem == null && !mc.player.isCreative() && Laying.count(mc.player.getInventory(), type, CableItem.colour(held)) < route.cells().size()) problem = "siliconics.lay.too_short";
        int colour = problem == null ? GOOD : BAD;
        if (route == null) for (LayState.Point p : state.points()) socket(p, colour);
        else {
            int place = Math.max(0, answer.place());
            for (int i = 0; i < route.cells().size(); i++) lines(route.cells().get(i), Curve.cell(place, type, Curve.ways(route, i, (c, s) -> 0)), colour, 4);
        }
        Component line = problem != null ? Laying.text(problem).copy().withStyle(s -> s.withColor(Theme.BAD)) : Component.translatable("siliconics.lay.length", route == null ? 0 : route.cells().size());
        Component reached = reach(mc, Seq.last(state.points()));
        Component after = reached != null ? reached : warned <= 0 ? Component.translatable("siliconics.lay.stop").withStyle(ChatFormatting.WHITE) : null;
        say(mc, after == null ? line : line.copy().append(". ").append(after));
    }

    /** Which part of a block a plug at this point would reach, for blocks with several. */
    private static @Nullable Component reach(Minecraft mc, LayState.Point p) {
        if (p.join().isPresent()) return Component.translatable("siliconics.lay.join");
        if (p.side().isEmpty() || !(mc.level.getBlockEntity(p.cell().relative(p.side().get())) instanceof DeviceHost host)) return null;
        return host.portName(p.side().get().getOpposite(), p.y());
    }

    /** Outlines the part a plug would reach in a block with several, such as a unit of a rack. */
    private static void box(Minecraft mc, LayState.Point p) {
        if (p.side().isEmpty()) return;
        BlockPos at = p.cell().relative(p.side().get());
        AABB part = mc.level.getBlockEntity(at) instanceof DeviceHost host ? host.portBox(p.side().get().getOpposite(), p.y()) : null;
        if (part != null) Gizmos.cuboid(part.move(at).inflate(0.01), GizmoStyle.stroke(GOOD, 3));
    }

    /** The piece of a block face a plug goes into. */
    private static void socket(LayState.Point p, int colour) {
        if (p.side().isEmpty()) { Gizmos.cuboid(new AABB(p.cell()).deflate(0.35), GizmoStyle.stroke(colour, 2)); return; }
        Vec3 at = Vec3.atCenterOf(p.cell()).relative(p.side().get(), 0.5);
        Gizmos.cuboid(AABB.ofSize(at, 0.2, 0.2, 0.2), GizmoStyle.stroke(colour, 2));
    }

    private static void follow(Minecraft mc, BlockPos start, int run) {
        ArrayDeque<BlockPos> todo = new ArrayDeque<>(List.of(start));
        Set<BlockPos> seen = new HashSet<>(todo);
        while (!todo.isEmpty() && seen.size() < FOLLOW) {
            BlockPos at = todo.remove();
            if (!(mc.level.getBlockEntity(at) instanceof CableEntity c)) continue;
            Strand s = c.strand(run);
            if (s == null) continue;
            lines(RunInfo.cell(at), s.boxes(), RUN, 3);
            for (Side side : Side.ALL) {
                if (!s.passes(side)) continue;
                BlockPos next = RunInfo.pos(RunInfo.cell(at).step(side));
                if (seen.add(next)) todo.add(next);
            }
        }
    }

    /** Draws a line along the middle of each piece of cable, over everything so that it can be followed through walls. */
    private static void lines(Cell cell, List<Box> boxes, int colour, float width) {
        Aabb last = null;
        for (Box b : boxes) {
            // A round jacket is made of two boxes with the same bounds.
            if (b.look() != Look.JACKET || b.bounds().equals(last)) continue;
            last = b.bounds();
            Aabb a = b.box();
            double[] from = {a.x0(), a.y0(), a.z0()}, to = {a.x1(), a.y1(), a.z1()};
            for (int q = 0; q < 3; q++) if (q != b.axis()) from[q] = to[q] = (from[q] + to[q]) / 2;
            Gizmos.line(inWorld(from, b.turn(), cell), inWorld(to, b.turn(), cell), colour, width).setAlwaysOnTop();
        }
    }

    private static Vec3 inWorld(double[] p, @Nullable Turn turn, Cell cell) {
        if (turn != null) {
            double[] o = {turn.ox(), turn.oy(), turn.oz()};
            int along = (turn.axis() + 1) % 3, across = (turn.axis() + 2) % 3;
            double angle = Math.toRadians(turn.degrees()), u = p[along] - o[along], v = p[across] - o[across];
            p[along] = o[along] + u * Math.cos(angle) - v * Math.sin(angle);
            p[across] = o[across] + u * Math.sin(angle) + v * Math.cos(angle);
        }
        return new Vec3(cell.x() + p[0] / 16, cell.y() + p[1] / 16, cell.z() + p[2] / 16);
    }
}
