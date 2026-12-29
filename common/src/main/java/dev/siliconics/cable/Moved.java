package dev.siliconics.cable;

import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import dev.siliconics.core.Turn;
import dev.siliconics.core.cable.Occupancy;
import dev.siliconics.core.cable.Places;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Servers;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.Networks;
import dev.siliconics.network.RunInfo;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/**
 * Cables after another mod, such as Create, has lifted blocks with their data and set them down elsewhere, perhaps turned
 * round. A run whose every block and device made the same move goes with them. Any other run that was touched is cut, and its
 * cable drops.
 */
final class Moved {
    private Moved() {}

    /** How the runs that arrived were moved, from {@link #arriving} until {@link #settle}. */
    private static final Map<Integer, Turn> TURNS = new HashMap<>();

    /** Finds out how carried cables were turned, and turns their parts to match, which the other mod cannot do. */
    static void arriving(Networks networks, List<TileEntity> in) {
        TURNS.clear();
        Map<Cell, Cell> went = new HashMap<>();
        Map<Integer, CableEntity> runs = new HashMap<>();
        for (TileEntity host : in) {
            if (host.isInvalid() || !(host.getWorld() instanceof WorldServer)) continue;
            Cell now = RunInfo.cell(host.getPos());
            if (host instanceof CableEntity c) {
                if (c.cameFrom() == null) continue;
                went.put(RunInfo.cell(c.cameFrom()), now);
                for (Strand s : c.strands()) runs.put(s.run(), c);
            } else if (host instanceof DeviceHost h) {
                h.devices(d -> {
                    Networks.Entry e = networks.entry(d.id());
                    if (e != null && !e.pos().pos().equals(host.getPos())) went.put(RunInfo.cell(e.pos().pos()), now);
                });
            }
        }
        if (runs.isEmpty()) return;
        runs.forEach((run, c) -> {
            RunInfo info = networks.run(run);
            Turn turn = info == null ? null : turn(info, c, went);
            if (turn != null) TURNS.put(run, turn);
        });
        for (TileEntity host : in) {
            if (!(host instanceof CableEntity c) || c.isInvalid() || c.cameFrom() == null) continue;
            for (Strand s : c.strands()) {
                Turn turn = TURNS.get(s.run());
                if (turn == null) continue;
                if (!turn.straight()) c.turn(turn);
                break;
            }
        }
    }

    /** The move that took every block of a run where it is now, or null. A straight run leaves a choice, so the other blocks decide. */
    private static @Nullable Turn turn(RunInfo info, CableEntity c, Map<Cell, Cell> went) {
        Cell from = RunInfo.cell(c.cameFrom()), to = RunInfo.cell(c.getPos());
        Turn best = null;
        long most = -1;
        for (Turn way : Turn.ALL) {
            Turn t = way.taking(from, to);
            if (!info.cells().stream().allMatch(cell -> t.apply(cell).equals(went.get(cell)))) continue;
            long agree = went.entrySet().stream().filter(e -> t.apply(e.getKey()).equals(e.getValue())).count();
            if (agree > most) {
                most = agree;
                best = t;
            }
        }
        return best;
    }

    /** @param devices devices that kept their id but changed place, and where each was */
    static void settle(Networks networks, List<TileEntity> in, Map<Long, BlockPos> devices) {
        Map<Integer, CableEntity> touched = new HashMap<>();
        for (TileEntity host : in) {
            if (!(host instanceof CableEntity c) || c.isInvalid() || c.cameFrom() == null || !(c.getWorld() instanceof WorldServer level)) continue;
            for (Strand s : c.strands()) {
                RunInfo info = networks.run(s.run());
                // A copy of a cable that is still in its place is no move. Nor is one whose old place cannot be looked at.
                if (info != null && info.cells().contains(RunInfo.cell(c.cameFrom())) && left(networks, info, c.cameFrom())) touched.put(s.run(), c);
            }
            c.settled();
        }
        Set<Integer> turned = new HashSet<>();
        touched.forEach((run, c) -> {
            RunInfo info = networks.run(run);
            WorldServer level = (WorldServer) c.getWorld();
            Turn turn = TURNS.get(run);
            if (info == null) return;
            RunInfo next = turn == null ? null : info.moved(Levels.dimension(level), turn);
            boolean whole = next != null && next.cells().stream().allMatch(cell -> level.isBlockLoaded(RunInfo.pos(cell)) && holds(level, RunInfo.pos(cell), run))
                    && info.plugs().stream().allMatch(p -> {
                        var device = networks.device(p.device());
                        BlockPos was = devices.get(p.device());
                        return device != null && was != null && turn.apply(RunInfo.cell(was)).equals(RunInfo.cell(device.pos()));
                    });
            if (!whole) networks.cut(run, level, c.getPos(), true);
            else {
                networks.moveRun(next);
                if (!turn.straight()) turned.add(run);
            }
        });
        arrange(networks, turned);
        TURNS.clear();
        // A machine that went off without its cable is not joined to it any longer.
        devices.forEach((id, was) -> {
            var device = networks.device(id);
            if (device == null) return;
            for (var joined : List.copyOf(networks.graph().runsOf(id))) {
                RunInfo info = networks.run(joined.id());
                // Both ends of a lead are in one block, so it always goes along.
                if (info == null || info.lead() || touched.containsKey(joined.id())) continue;
                if (joined.a().device() == id || joined.b().device() == id) networks.cut(joined.id(), device.level(), device.pos(), true);
                else networks.unplug(joined.id(), id);
            }
        });
    }

    /** The places in a bundle are not the same seen from another side, so turned runs are given new ones. */
    private static void arrange(Networks networks, Set<Integer> turned) {
        if (turned.isEmpty()) return;
        List<RunInfo> runs = turned.stream().sorted().map(networks::run).toList();
        WorldServer level = Servers.getLevel(networks.server(), runs.getFirst().level());
        Occupancy taken = new Occupancy();
        Set<Cell> near = new HashSet<>();
        for (RunInfo run : runs) for (Cell cell : run.cells()) {
            near.add(cell);
            for (Side s : Side.ALL) near.add(cell.step(s));
        }
        for (Cell cell : near) if (level.isBlockLoaded(RunInfo.pos(cell)) && level.getTileEntity(RunInfo.pos(cell)) instanceof CableEntity c) c.occupy(taken, turned);
        var places = Places.settle(runs.stream().map(RunInfo::route).toList(), taken, runs.stream().map(RunInfo::place).toList());
        for (int i = 0; i < runs.size(); i++) {
            // Cables that overlap a little are better than cables that fall out.
            RunInfo next = places.isEmpty() ? runs.get(i) : runs.get(i).withPlace(places.get().get(i));
            networks.moveRun(next);
            Networks.blocks.refresh(networks, next);
        }
    }

    private static boolean left(Networks networks, RunInfo info, BlockPos was) {
        WorldServer level = Servers.openLevel(networks.server(), info.level());
        return level != null && level.isBlockLoaded(was) && !holds(level, was, info.id());
    }
    private static boolean holds(WorldServer level, BlockPos pos, int run) { return level.getTileEntity(pos) instanceof CableEntity c && c.strand(run) != null; }
}
