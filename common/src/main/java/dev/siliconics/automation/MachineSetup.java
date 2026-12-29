package dev.siliconics.automation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.siliconics.network.GraphCodecs;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;
import net.minecraft.util.EnumFacing;

/**
 * How a machine card works its machine.
 *
 * @param sides    what each side of the machine is for, in the order of {@link Direction}, or empty while the player has not chosen
 * @param push     whether the card puts ingredients in
 * @param pull     when the card takes results out
 * @param blocking what has to happen before the next set of ingredients goes in
 */
public record MachineSetup(List<Use> sides, boolean push, Pull pull, Blocking blocking) {
    public enum Use {
        OFF, IN, OUT, BOTH;
        boolean in() { return this == IN || this == BOTH; }
        boolean out() { return this == OUT || this == BOTH; }
    }
    /** Take what a job waits for, take everything that is finished, or leave it to the machine to hand its results over. */
    public enum Pull { JOBS, ALWAYS, NEVER }
    public enum Blocking { OFF, INGREDIENTS, EMPTY, RESULTS, PULSE }

    private static final int SIDES = EnumFacing.values().length;
    public static final MachineSetup DEFAULT = new MachineSetup(List.of(), true, Pull.JOBS, Blocking.OFF);
    public static final Codec<MachineSetup> CODEC = RecordCodecBuilder.create(i -> i.group(
            GraphCodecs.names(Use.class, Use.OFF).listOf().optionalFieldOf("sides", List.of()).forGetter(MachineSetup::sides),
            Codec.BOOL.optionalFieldOf("push", true).forGetter(MachineSetup::push),
            GraphCodecs.names(Pull.class, Pull.JOBS).optionalFieldOf("pull", Pull.JOBS).forGetter(MachineSetup::pull),
            GraphCodecs.names(Blocking.class, Blocking.OFF).optionalFieldOf("blocking", Blocking.OFF).forGetter(MachineSetup::blocking)).apply(i, MachineSetup::new));

    public MachineSetup { sides = sides.size() == SIDES ? List.copyOf(sides) : List.of(); }

    /** What a side is for. Until the player chooses, things go in at the top and come out at the bottom, or both at the one side the card names. */
    public Use use(EnumFacing side, Optional<EnumFacing> only) {
        if (!sides.isEmpty()) return sides.get(side.ordinal());
        if (only.isPresent()) return only.get() == side ? Use.BOTH : Use.OFF;
        return side == EnumFacing.UP ? Use.IN : side == EnumFacing.DOWN ? Use.OUT : Use.OFF;
    }

    /** The same with one side moved on to its next use. */
    MachineSetup next(EnumFacing side, Optional<EnumFacing> only) {
        List<Use> now = new ArrayList<>();
        for (EnumFacing d : EnumFacing.values()) now.add(use(d, only));
        now.set(side.ordinal(), after(now.get(side.ordinal()), Use.values()));
        return new MachineSetup(now, push, pull, blocking);
    }
    MachineSetup turned(UnaryOperator<EnumFacing> turn) {
        if (sides.isEmpty()) return this;
        Use[] now = new Use[SIDES];
        Arrays.fill(now, Use.OFF);
        for (EnumFacing d : EnumFacing.values()) now[turn.apply(d).ordinal()] = sides.get(d.ordinal());
        return new MachineSetup(List.of(now), push, pull, blocking);
    }
    MachineSetup withPush(boolean v) { return new MachineSetup(sides, v, pull, blocking); }
    MachineSetup nextPull() { return new MachineSetup(sides, push, after(pull, Pull.values()), blocking); }
    MachineSetup nextBlocking() { return new MachineSetup(sides, push, pull, after(blocking, Blocking.values())); }
    public MachineSetup withPull(Pull v) { return new MachineSetup(sides, push, v, blocking); }
    public MachineSetup withBlocking(Blocking v) { return new MachineSetup(sides, push, pull, v); }

    private static <E extends Enum<E>> E after(E now, E[] all) { return all[(now.ordinal() + 1) % all.length]; }
}
