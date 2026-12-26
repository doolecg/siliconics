package dev.siliconics.cable;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.core.CableType;
import dev.siliconics.core.Cell;
import dev.siliconics.core.Side;
import dev.siliconics.core.cable.Box;
import dev.siliconics.core.cable.Curve;
import dev.siliconics.core.cable.Way;
import dev.siliconics.network.RunInfo;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleBiFunction;

/**
 * The piece of one run inside one block.
 *
 * @param joint the device of the joint it ends at in this block, or 0
 */
public record Strand(int run, CableType type, int colour, int place, List<Way> ways, long joint) {
    private static final Codec<Way> WAY = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 5).fieldOf("side").forGetter(w -> w.side().ordinal()), Codec.BOOL.optionalFieldOf("plug", false).forGetter(Way::plug),
            Codec.DOUBLE.optionalFieldOf("stop", 0.0).forGetter(Way::stop)).apply(i, (s, p, d) -> new Way(Side.ALL[s], p, d)));
    public static final Codec<Strand> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("run").forGetter(Strand::run), RunInfo.TYPE.fieldOf("type").forGetter(Strand::type),
            Codec.INT.optionalFieldOf("colour", -1).forGetter(Strand::colour), Codec.INT.fieldOf("place").forGetter(Strand::place),
            WAY.listOf().fieldOf("ways").forGetter(Strand::ways),
            Codec.LONG.optionalFieldOf("joint", 0L).forGetter(Strand::joint)).apply(i, Strand::new));

    public Strand { ways = List.copyOf(ways); }

    /** @param stops depth of the part on each side of a cell, in sixteenths of a block */
    public static Strand of(RunInfo run, int index, ToDoubleBiFunction<Cell, Side> stops) {
        return new Strand(run.id(), run.type(), run.colour(), run.place(), Curve.ways(run.route(), index, stops), run.joint(run.cells().get(index)));
    }

    public List<Box> boxes() { return Curve.cell(place, type, ways); }
    public boolean passes(Side side) { return ways.stream().anyMatch(w -> w.side() == side && !w.plug()); }
    public boolean plugs(Side side) { return ways.stream().anyMatch(w -> w.side() == side && w.plug()); }

    public Strand withPlug(Side side, double stop) {
        List<Way> next = new ArrayList<>(ways);
        next.add(new Way(side, true, stop));
        return new Strand(run, type, colour, place, next, joint);
    }
}
