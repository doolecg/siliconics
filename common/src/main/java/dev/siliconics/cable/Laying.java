package dev.siliconics.cable;

import dev.siliconics.core.Seq;
import dev.siliconics.Packets;
import dev.siliconics.core.CableType;
import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import dev.siliconics.core.cable.End;
import dev.siliconics.core.cable.Occupancy;
import dev.siliconics.core.cable.Places;
import dev.siliconics.core.cable.Route;
import dev.siliconics.core.cable.RouteFinder;
import dev.siliconics.core.net.PortRef;
import dev.siliconics.core.security.Right;
import dev.siliconics.sound.Sounds;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.RunInfo;
import dev.siliconics.platform.Platform;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

/** Works out where a cable goes, the same way for the preview and for the server, and then lays it. */
public final class Laying {
    /** @param problem a translation key saying why the cable cannot be laid, or null */
    public record Result(@Nullable Route route, int place, @Nullable String problem) {
        static Result no(String why) { return new Result(null, -1, "siliconics.lay." + why); }
    }

    /** The part put between a cable and a block of another mod or the game. Set by the port plate feature. */
    public static Supplier<PartKind> plate = () -> null;

    private Laying() {}

    /** Tells a player why something about a cable cannot be done. Their game keeps it up for a while beside the length of the cable. */
    public static void warn(ServerPlayer player, String problem) { Packets.send(player, "lay_problem", buf -> buf.writeUtf(problem)); }

    /** Whether a cable in front of this side of a block has something to plug into. */
    public static boolean takesCable(Level level, BlockPos pos, Direction side) {
        if (level.getBlockEntity(pos) instanceof DeviceHost h && !(plate.get() != null && h.wantsPlate(side))) return !(h instanceof CableEntity);
        BlockState s = level.getBlockState(pos);
        // Plain blocks guide the cable. Anything with an inside, or that another mod can be asked about, gets a plate.
        return plate.get() != null && (level.getBlockEntity(pos) != null || s.hasAnalogOutputSignal());
    }

    /** @param finish true to demand a plug at the end */
    public static Result route(Level level, CableType type, LayState state, boolean finish) {
        Result joined = route(level, type, state, finish, true, true);
        if (!"siliconics.lay.full".equals(joined.problem())) return joined;
        // Cables that turn in the same block can be in each other's way even when there is room left, so try a way beside them.
        Result apart = route(level, type, state, finish, false, false);
        if (apart.problem() == null) return apart;
        // The long search may come upon another way that is as good, and there may be room in that one.
        Result other = route(level, type, state, finish, true, false);
        return other.problem() == null ? other : joined;
    }

    private static Result route(Level level, CableType type, LayState state, boolean finish, boolean join, boolean quick) {
        List<LayState.Point> points = state.points();
        if (finish && !Seq.last(points).ends()) return Result.no("no_port");
        // Cables that meet at a joint are not in each other's way there.
        Map<Cell, Set<Integer>> joined = new HashMap<>();
        int like = -1;
        for (LayState.Point p : points) if (p.join().isPresent()) {
            Strand s = strand(level, p);
            if (s == null) return Result.no("no_port");
            Set<Integer> there = new HashSet<>(Set.of(s.run()));
            if (s.joint() != 0) for (Strand o : entity(level, RunInfo.cell(p.cell())).strands()) if (o.joint() == s.joint()) there.add(o.run());
            if (joined.put(RunInfo.cell(p.cell()), there) != null) return Result.no("join_apart");
            like = s.place();
        }
        List<Cell> cells = new ArrayList<>();
        Set<Cell> seen = new HashSet<>();
        Map<Cell, Boolean> pass = new HashMap<>();
        java.util.function.Predicate<Cell> open = c -> pass.computeIfAbsent(c, k -> CableBlock.canPass(level, RunInfo.pos(k)) && strands(level, k) < Places.COUNT);
        for (int i = 0; i < points.size(); i++) {
            Cell to = RunInfo.cell(points.get(i).cell());
            if (i == 0) { if (!open.test(to)) return Result.no("blocked"); cells.add(to); seen.add(to); continue; }
            Cell from = Seq.last(cells);
            if (from.equals(to)) continue;
            int most = type.maxLength - cells.size() + 1;
            Optional<List<Cell>> leg = RouteFinder.find(from, to, most, c -> (c.equals(from) || !seen.contains(c)) && open.test(c),
                    c -> strands(level, c) > 0 == join, c -> touches(level, c), quick ? cables(level, from, to, most) : null);
            if (leg.isEmpty()) return Result.no(distance(from, to) + cells.size() > type.maxLength ? "too_long" : "blocked");
            for (Cell c : leg.get().subList(1, leg.get().size())) { cells.add(c); seen.add(c); }
        }
        Set<End> ends = new LinkedHashSet<>();
        for (LayState.Point p : points) p.side().ifPresent(d -> ends.add(new End(RunInfo.cell(p.cell()), Side.ALL[d.ordinal()])));
        Route route = new Route(type, cells, List.copyOf(ends));
        Occupancy taken = new Occupancy();
        Set<Cell> near = new HashSet<>(cells);
        for (Cell c : cells) for (Side s : Side.ALL) near.add(c.step(s));
        for (Cell c : near) if ((Object) entity(level, c) instanceof CableEntity e) e.occupy(taken, joined.getOrDefault(c, Set.of()));
        // A plate that is still to be made already takes its space.
        for (End e : ends) if (needsPlate(level, e)) {
            CablePart p = plate.get().make().apply(new CableEntity(RunInfo.pos(e.cell()), Cables.BLOCK.get().defaultBlockState()), e.side());
            CableEntity.occupy(taken, p);
        }
        // Something narrow, such as the mast of a dish, takes a plug only where its connection box is.
        java.util.function.IntPredicate fits = at -> {
            for (End e : ends) {
                Direction to = Direction.values()[e.side().ordinal()];
                if (level.getBlockEntity(RunInfo.pos(e.cell().step(e.side()))) instanceof DeviceHost h && !h.takesPlug(to.getOpposite(), Places.point(at))) return false;
            }
            return true;
        };
        int place = Places.pick(route, taken, like, fits);
        return place < 0 ? new Result(route, -1, "siliconics.lay.full") : new Result(route, place, null);
    }

    /** The blocks with a cable that a way between two blocks could go through. */
    private static List<Cell> cables(Level level, Cell from, Cell to, int most) {
        // Longer ways along cables cost more than one through nothing but air.
        long direct = distance(from, to), far = Math.min(most - 1, 6 * direct + 20);
        int round = (int) (far - direct) / 2;
        List<Cell> out = new ArrayList<>();
        if (round < 0) return out;
        for (int x = Math.min(from.x(), to.x()) - round >> 4; x <= Math.max(from.x(), to.x()) + round >> 4; x++) for (int z = Math.min(from.z(), to.z()) - round >> 4; z <= Math.max(from.z(), to.z()) + round >> 4; z++) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
            if (chunk == null) continue;
            for (BlockEntity be : chunk.getBlockEntities().values()) if (be instanceof CableEntity e && !e.strands().isEmpty() && distance(from, e.cell()) + distance(e.cell(), to) <= far) out.add(e.cell());
        }
        return out;
    }

    private static long distance(Cell a, Cell b) { return Math.abs((long) a.x() - b.x()) + Math.abs((long) a.y() - b.y()) + Math.abs((long) a.z() - b.z()); }
    private static @Nullable CableEntity entity(Level level, Cell c) { BlockPos p = RunInfo.pos(c); return level.isLoaded(p) && level.getBlockEntity(p) instanceof CableEntity e ? e : null; }
    /** The piece of cable that a point joins, or null if it is gone. */
    private static @Nullable Strand strand(Level level, LayState.Point p) { CableEntity e = entity(level, RunInfo.cell(p.cell())); return e == null || p.join().isEmpty() ? null : e.strand(p.join().get()); }
    private static int strands(Level level, Cell c) { CableEntity e = entity(level, c); return e == null ? 0 : e.strands().size(); }
    private static boolean touches(Level level, Cell c) {
        for (Side s : Side.ALL) { BlockPos p = RunInfo.pos(c.step(s)); if (level.isLoaded(p) && !CableBlock.canPass(level, p)) return true; }
        return false;
    }
    private static boolean needsPlate(Level level, End e) {
        CableEntity c = entity(level, e.cell());
        if (c != null && c.part(e.side()) != null) return false;
        if (!(level.getBlockEntity(RunInfo.pos(e.cell().step(e.side()))) instanceof DeviceHost h)) return true;
        return plate.get() != null && h.wantsPlate(Direction.values()[e.side().ordinal()].getOpposite());
    }

    /** Turns the cell into a cable block if it is not one yet. */
    private static CableEntity open(ServerLevel level, BlockPos pos, ServerPlayer player) {
        if (!(level.getBlockEntity(pos) instanceof CableEntity)) level.setBlock(pos, Cables.BLOCK.get().defaultBlockState(), 3);
        CableEntity c = (CableEntity) level.getBlockEntity(pos);
        if (c.owner() == null) c.owner(player.getUUID());
        return c;
    }

    /** Lays the cable and takes it from the player. Returns why not, or null when done. */
    public static @Nullable String lay(ServerPlayer player, CableType type, int colour, LayState state) { return lay(player, type, colour, state, player.isCreative()); }
    /** @param free lays it without taking cable from the player */
    public static @Nullable String lay(ServerPlayer player, CableType type, int colour, LayState state, boolean free) {
        ServerLevel level = player.serverLevel();
        Networks n = Networks.of(level.getServer());
        Result r = route(level, type, state, true);
        if (r.problem() != null) return r.problem();
        List<LayState.Point> plugs = state.points().stream().filter(LayState.Point::ends).toList();
        // The run ends at the first and last point. The points between are served on the way.
        List<LayState.Point> order = new ArrayList<>(List.of(plugs.get(0), Seq.last(plugs)));
        order.addAll(plugs.subList(1, plugs.size() - 1));
        int need = r.route().cells().size() - (order.get(0).join().isPresent() ? 1 : 0);
        if (!free && count(player.getInventory(), type, colour) < need) return "siliconics.lay.too_short";
        for (Cell c : r.route().cells()) if (!Platform.GET.mayPlace(player, RunInfo.pos(c))) return "siliconics.lay.protected";

        List<CablePart> made = new ArrayList<>();
        List<NetDevice> devices = new ArrayList<>();
        List<RunInfo.Plug> ends = new ArrayList<>();
        String problem = null;
        // Cables to join to, by their place among the ends. They are only cut once nothing else can go wrong.
        Map<Integer, Strand> joins = new HashMap<>();
        for (LayState.Point p : order) {
            if (p.join().isPresent()) {
                Strand s = strand(level, p);
                RunInfo info = s == null ? null : n.run(s.run());
                if (info == null || devices.size() >= 2) problem = "siliconics.lay.no_port";
                else if (s.type() != type || s.colour() != colour) problem = "siliconics.lay.join_unlike";
                else if (!n.allows(player, info.plugs().get(0).device(), Right.REWIRE)) problem = "siliconics.refused.rewire";
                else if (joins.values().stream().anyMatch(o -> o.run() == s.run()) || devices.stream().anyMatch(d -> info.plugs().stream().anyMatch(q -> q.device() == d.id()))) problem = "siliconics.lay.same";
                if (problem != null) break;
                joins.put(devices.size(), s);
                // One of the devices that the cable reaches stands in for the joint until it is made.
                NetDevice near = info.plugs().stream().map(q -> n.device(q.device())).filter(java.util.Objects::nonNull).findFirst().orElse(null);
                if (near == null) { problem = "siliconics.lay.no_port"; break; }
                devices.add(near);
                ends.add(new RunInfo.Plug(0, RunInfo.cell(p.cell()), null));
                continue;
            }
            Side side = Side.ALL[p.side().get().ordinal()];
            End end = new End(RunInfo.cell(p.cell()), side);
            if (needsPlate(level, end)) {
                CableEntity c = open(level, p.cell(), player);
                CablePart part = plate.get().make().apply(c, side);
                c.put(part);
                made.add(part);
            }
            NetDevice d = device(level, p, type);
            if (d != null) n.attach(d.host);
            if (d == null) problem = refusal(level, p, type);
            else if (!n.allows(player, d.id(), Right.REWIRE)) problem = "siliconics.refused.rewire";
            else if (devices.contains(d)) problem = "siliconics.lay.same";
            // The first two are the ends of the run. The rest are served on the way.
            else if (devices.size() >= 2 && type.carriesData() && !d.tappable()) problem = "siliconics.lay.no_tap";
            else { devices.add(d); ends.add(new RunInfo.Plug(d.id(), end.cell(), side)); }
            if (problem != null) break;
        }
        int along = 0;
        for (int i = 0; problem == null && i < 2; i++) {
            along += (Object) joins.get(i) instanceof Strand s ? joinedLength(n, n.run(s.run())) : joinedLength(n, devices.get(i));
            if (!((Object) joins.get(i) instanceof Strand s) && n.freePort(devices.get(i), type).isEmpty()) problem = full(devices.get(i), type);
        }
        if (problem == null && need + along > type.maxLength) problem = "siliconics.lay.too_long";
        if (problem == null && type.carriesData()) {
            Long[] ids = new Long[devices.size()];
            for (int i = 0; i < ids.length; i++) ids[i] = (Object) joins.get(i) instanceof Strand s ? n.run(s.run()).plugs().get(0).device() : devices.get(i).id();
            if (!n.mayJoin(player, ids)) problem = "siliconics.refused.older";
        }
        for (int i = 0; problem == null && i < 2; i++) if ((Object) joins.get(i) instanceof Strand s) {
            Joint joint = ((CableEntity) level.getBlockEntity(order.get(i).cell())).join(n, s);
            if (joint == null) { problem = "siliconics.lay.refused"; break; }
            devices.set(i, joint);
            ends.set(i, new RunInfo.Plug(joint.id(), ends.get(i).cell(), null));
        }
        OptionalInt a = problem == null ? n.freePort(devices.get(0), type) : OptionalInt.empty(), b = problem == null ? n.freePort(devices.get(1), type) : OptionalInt.empty();
        if (problem == null && (a.isEmpty() || b.isEmpty())) problem = full(devices.get(a.isEmpty() ? 0 : 1), type);
        if (problem == null) {
            RunInfo info = new RunInfo(n.newRunId(), type, colour, level.dimension(), r.route().cells(), ends, r.place());
            if (n.addRun(info, new PortRef(devices.get(0).id(), a.getAsInt()), new PortRef(devices.get(1).id(), b.getAsInt()))) {
                for (Cell c : info.cells()) open(level, RunInfo.pos(c), player).refresh(n, info.id(), info);
                if (!free) take(player.getInventory(), type, colour, need);
                Sounds.play(level, order.get(1).cell(), Sounds.PLUG);
                return null;
            }
            problem = "siliconics.lay.refused";
        }
        for (CablePart p : made) p.cable.remove(p, false, false);
        return problem;
    }

    /** Says which machine has no port left, because a player may have clicked another one than they meant to. */
    public static String full(NetDevice d, CableType type) {
        if (type == CableType.HEAVY && !d.accepts(type)) return "siliconics.lay.no_heavy_port:" + d.kind();
        return "siliconics.lay." + (type == CableType.FIBRE ? "no_fibre_port" : type.carriesData() ? "no_free_port" : "no_power_port") + ":" + d.kind();
    }
    /** The words for a problem. Some name a machine after a colon. */
    public static Component text(String problem) {
        int at = problem.indexOf(':');
        return at < 0 ? Component.translatable(problem) : Component.translatable(problem.substring(0, at), Component.translatable(problem.substring(at + 1)));
    }

    /** Blocks of cable in a run, with those of the runs it is joined on to. */
    private static int joinedLength(Networks n, RunInfo run) {
        for (RunInfo.Plug p : run.plugs()) if ((Object) n.device(p.device()) instanceof NetDevice d && d.passesCable()) return joinedLength(n, d);
        return run.cells().size();
    }

    /** Blocks of cable already joined on to a device that only passes one cable through. */
    private static int joinedLength(Networks n, NetDevice end) {
        int length = 0;
        Set<Integer> counted = new HashSet<>();
        java.util.Deque<NetDevice> todo = new java.util.ArrayDeque<>(List.of(end));
        while (!todo.isEmpty()) {
            NetDevice d = todo.remove();
            if (!d.passesCable()) continue;
            for (var run : n.graph().runsOf(d.id())) {
                if (!counted.add(run.id())) continue;
                length += run.length();
                for (PortRef p : List.of(run.a(), run.b())) {
                    NetDevice other = n.device(p.device());
                    if (other != null && other != d) todo.add(other);
                }
            }
        }
        return length;
    }

    private static String refusal(ServerLevel level, LayState.Point p, CableType type) {
        Direction side = p.side().get();
        String why = level.getBlockEntity(p.cell().relative(side)) instanceof DeviceHost h ? h.refuses(side.getOpposite(), p.y(), type) : null;
        return why == null ? "siliconics.lay.no_port" : why;
    }
    private static @Nullable NetDevice device(ServerLevel level, LayState.Point p, CableType type) {
        Direction side = p.side().get();
        if (level.getBlockEntity(p.cell()) instanceof CableEntity c && c.part(side) != null) return c.part(side).device();
        if (!(level.getBlockEntity(p.cell().relative(side)) instanceof DeviceHost h)) return null;
        return h.port() == null || h.port() == side.getOpposite() ? h.deviceAt(side.getOpposite(), p.y(), type) : null;
    }

    private static boolean same(ItemStack s, CableType type, int colour) { return s.getItem() instanceof CableItem c && c.type == type && CableItem.colour(s) == colour; }
    public static int count(Inventory inv, CableType type, int colour) {
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) if (same(inv.getItem(i), type, colour)) n += inv.getItem(i).getCount();
        return n;
    }
    private static void take(Inventory inv, CableType type, int colour, int n) {
        for (int i = 0; i < inv.getContainerSize() && n > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!same(s, type, colour)) continue;
            int some = Math.min(n, s.getCount());
            s.shrink(some);
            n -= some;
        }
        inv.setChanged();
    }

    /**
     * Puts a part on one side of a cable block, and plugs it into a run that passes there.
     *
     * @param run the run to plug into, or 0 for the first that fits
     * @return why not, or null when done
     */
    public static @Nullable String place(ServerPlayer player, BlockPos pos, Direction direction, PartKind kind, ItemStack from, int run) {
        ServerLevel level = player.serverLevel();
        Networks n = Networks.of(level.getServer());
        Side side = Side.ALL[direction.ordinal()];
        if (!Platform.GET.mayPlace(player, pos)) return "siliconics.lay.protected";
        CableEntity c = level.getBlockEntity(pos) instanceof CableEntity e ? e : null;
        if (c != null && (c.part(side) != null || c.strands().stream().anyMatch(s -> s.passes(side) || s.plugs(side)))) return "siliconics.lay.side_taken";
        if (c != null) for (Strand s : c.strands()) {
            RunInfo info = n.run(s.run());
            if (info != null && !n.allows(player, info.plugs().get(0).device(), Right.REWIRE)) return "siliconics.refused.rewire";
        }
        c = open(level, pos, player);
        CablePart part = kind.make().apply(c, side);
        part.restore(from);
        c.put(part);
        n.attach(c);
        List<Strand> order = new ArrayList<>(c.strands());
        order.sort(java.util.Comparator.comparingInt(s -> s.run() == run ? 0 : 1));
        for (Strand s : order) if (s.type().carriesData() && tap(n, c, part, s)) break;
        c.lookChanged();
        return null;
    }

    /** Serves a part from a run that passes through its block, if the plug fits between the other cables. */
    static boolean tap(Networks n, CableEntity c, CablePart part, Strand s) {
        Occupancy taken = new Occupancy();
        for (Strand other : c.strands()) if (other != s) taken.add(c.cell(), other.boxes());
        if (!taken.clear(c.cell(), s.withPlug(part.side, CableEntity.depth(part)).boxes())) return false;
        if (!n.plug(s.run(), part.device(), new RunInfo.Plug(part.device().id(), c.cell(), part.side))) return false;
        c.refresh(n, s.run(), n.run(s.run()));
        return true;
    }
}
