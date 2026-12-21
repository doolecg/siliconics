package dev.siliconics.network;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.core.CableType;
import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import dev.siliconics.core.Turn;
import dev.siliconics.core.cable.End;
import dev.siliconics.core.cable.Route;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * Where a run goes in the world. What it joins is in the graph. A lead inside a rack is a run without any blocks.
 *
 * @param colour a dye colour, 0 to 15, or -1 for the plain jacket
 * @param cells  every block it passes through, in order
 * @param plugs  the devices it plugs into: both ends first, then taps
 */
public record RunInfo(int id, CableType type, int colour, ResourceKey<Level> level, List<Cell> cells, List<Plug> plugs, int place) {
    /** @param side null where the run ends at a joint with other cables, inside the block */
    public record Plug(long device, Cell cell, @Nullable Side side) {
        static final Codec<Plug> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.LONG.fieldOf("device").forGetter(Plug::device), CELL.fieldOf("at").forGetter(Plug::cell),
                SIDE.optionalFieldOf("side").forGetter(p -> Optional.ofNullable(p.side()))).apply(i, (d, c, s) -> new Plug(d, c, s.orElse(null))));
    }

    static final Codec<Cell> CELL = Codec.LONG.xmap(l -> cell(BlockPos.of(l)), c -> pos(c).asLong());
    static final Codec<Side> SIDE = Codec.intRange(0, 5).xmap(i -> Side.ALL[i], Side::ordinal);
    /** The cable with this id, or null if this version has none. */
    public static @Nullable CableType type(String id) {
        for (CableType t : CableType.values()) if (t.id.equals(id)) return t;
        return null;
    }
    public static final Codec<CableType> TYPE = Codec.STRING.comapFlatMap(id -> {
        CableType t = type(id);
        return t == null ? DataResult.error(() -> "Unknown cable type " + id) : DataResult.success(t);
    }, t -> t.id);
    public static final Codec<RunInfo> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("id").forGetter(RunInfo::id), TYPE.fieldOf("type").forGetter(RunInfo::type),
            Codec.INT.optionalFieldOf("colour", -1).forGetter(RunInfo::colour),
            ResourceKey.codec(Registries.DIMENSION).fieldOf("level").forGetter(RunInfo::level),
            CELL.listOf().fieldOf("cells").forGetter(RunInfo::cells), Plug.CODEC.listOf().fieldOf("plugs").forGetter(RunInfo::plugs),
            Codec.INT.fieldOf("place").forGetter(RunInfo::place)).apply(i, RunInfo::new));

    public RunInfo { cells = List.copyOf(cells); plugs = List.copyOf(plugs); }

    public static Cell cell(BlockPos p) { return new Cell(p.getX(), p.getY(), p.getZ()); }
    public static BlockPos pos(Cell c) { return new BlockPos(c.x(), c.y(), c.z()); }

    public Route route() {
        List<End> ends = new ArrayList<>();
        for (Plug p : plugs) if (p.side() != null) ends.add(new End(p.cell(), p.side()));
        return new Route(type, cells, ends);
    }
    /** The joint this run ends at in a block, or 0. */
    public long joint(Cell at) {
        for (Plug p : plugs) if (p.side() == null && p.cell().equals(at)) return p.device();
        return 0;
    }
    /** Blocks of cable it took to lay. A run that starts at a joint shares its first block with the cable it was joined to. */
    public int used() { return lead() ? 0 : cells.size() - (plugs.getFirst().side() == null ? 1 : 0); }
    /** Whether this is a lead between two units of one rack. */
    public boolean lead() { return cells.isEmpty(); }

    /** The same run in another place. */
    public RunInfo moved(ResourceKey<Level> to, Turn by) {
        return new RunInfo(id, type, colour, to, cells.stream().map(by::apply).toList(),
                plugs.stream().map(p -> new Plug(p.device(), by.apply(p.cell()), p.side() == null ? null : by.apply(p.side()))).toList(), place);
    }
    public RunInfo withPlace(int place) { return new RunInfo(id, type, colour, level, cells, plugs, place); }
    public RunInfo withPlugs(List<Plug> plugs) { return new RunInfo(id, type, colour, level, cells, plugs, place); }
    public RunInfo withColour(int colour) { return new RunInfo(id, type, colour, level, cells, plugs, place); }
}
