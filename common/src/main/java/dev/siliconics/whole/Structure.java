package dev.siliconics.whole;

import dev.siliconics.Siliconics;
import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.core.Cell;
import dev.siliconics.core.whole.Plan;
import dev.siliconics.quantum.Frame;
import dev.siliconics.quantum.Quantum;
import dev.siliconics.quantum.QuantumPort;
import dev.siliconics.quantum.ShellBlocks;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** A structure that players build block by block and that turns into one large model once it is whole. */
public enum Structure {
    TUNNEL(() -> Wholes.TUNNEL_FRAME.get()), REACTOR(() -> Wholes.REACTOR_FRAME.get());

    public final Plan plan = read(name().toLowerCase(Locale.ROOT));
    private final Supplier<FrameBlock> frame;

    Structure(Supplier<FrameBlock> frame) { this.frame = frame; }

    private static Plan read(String name) {
        String path = "/assets/" + Siliconics.ID + "/plans/" + name + ".txt";
        try (InputStream in = Structure.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("no " + path);
            return Plan.read(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** What is wrong at one place. @param wanted what should stand there */
    public record Fault(String why, BlockPos at, Block wanted) {
        public Component text() {
            return why.equals("missing") ? Text.of("whole.missing", wanted.getName(), at.getX(), at.getY(), at.getZ()) : Text.of("whole." + why, at.getX(), at.getY(), at.getZ());
        }
    }

    /** Quarter turns to the right that bring the front from the north to this side. */
    static int quarters(Direction facing) { return switch (facing) { case EAST -> 1; case SOUTH -> 2; case WEST -> 3; default -> 0; }; }
    /** Where a place of the plan lies in the world. */
    public static BlockPos at(BlockPos core, Direction facing, Cell place) {
        Cell c = Plan.turned(place, quarters(facing));
        return core.offset(c.x(), c.y(), c.z());
    }
    /** Where the core lies, seen from the block at a place of the plan. */
    static BlockPos core(BlockPos block, Direction facing, Cell place) {
        Cell c = Plan.turned(place, quarters(facing));
        return block.offset(-c.x(), -c.y(), -c.z());
    }

    /** The block for a place. At one socket a port stands instead. */
    public Block block(Plan.Kind kind) {
        return switch (kind) { case FRAME, SOCKET -> frame.get(); case GLASS -> Quantum.GLASS.get(); case EMPTY, CORE -> Blocks.AIR; };
    }
    /** The socket that has the port, or the first one while there is none. */
    private Plan.Place socket(ServerLevel level, BlockPos core, Direction facing) {
        Plan.Place first = null;
        for (Plan.Place p : plan.places()) {
            if (p.kind() != Plan.Kind.SOCKET) continue;
            BlockPos at = at(core, facing, p.at());
            if (level.isLoaded(at) && level.getBlockState(at).is(Quantum.PORT.get())) return p;
            if (first == null) first = p;
        }
        return first;
    }

    /** The first {@code most} things that are wrong, or null while part of the place is not loaded. */
    @Nullable List<Fault> faults(ServerLevel level, BlockPos core, Direction facing, int most) {
        List<Fault> out = new ArrayList<>();
        Plan.Place socket = socket(level, core, facing);
        for (Plan.Place p : plan.places()) {
            if (p.kind() == Plan.Kind.CORE) continue;
            BlockPos at = at(core, facing, p.at());
            if (!level.isLoaded(at)) return null;
            BlockState state = level.getBlockState(at);
            Block wanted = p == socket ? Quantum.PORT.get() : block(p.kind());
            String why = p.kind() == Plan.Kind.EMPTY ? state.isAir() ? null : "in_the_way" : !state.is(wanted) ? "missing" : taken(level, at, state, core) ? "taken" : null;
            if (why == null) continue;
            out.add(new Fault(why, at, wanted));
            if (out.size() >= most) break;
        }
        return out;
    }

    /** Whether a block is already part of another structure that is whole. */
    private static boolean taken(ServerLevel level, BlockPos at, BlockState state, BlockPos core) {
        if (state.getBlock() instanceof FrameBlock f) {
            BlockPos other = f.core(state, at);
            return other != null && !other.equals(core) && level.getBlockEntity(other) instanceof CoreEntity c && c.whole();
        }
        if (level.getBlockEntity(at) instanceof QuantumPort port) return port.computer() != null || port.whole() != null && !port.whole().getBlockPos().equals(core);
        return state.is(Quantum.GLASS.get()) && state.getValue(ShellBlocks.PART) != 0 && (Object) Frame.near(level, at) instanceof dev.siliconics.quantum.Cryostat c && c.formed();
    }

    @Nullable QuantumPort port(ServerLevel level, BlockPos core, Direction facing) {
        return level.getBlockEntity(at(core, facing, socket(level, core, facing).at())) instanceof QuantumPort port ? port : null;
    }

    /** When the lamps at a place change. The stand comes first. Then they run up both sides of the ring of a tunnel, or once round a reactor. */
    private int step(Cell at) {
        if (this == TUNNEL) return at.z() <= 1 ? Sweep.step(0.2 * (at.y() + 3) / 4) : Sweep.step(0.2 + 0.8 * Math.abs(Math.atan2(at.x(), -at.y())) / Math.PI);
        return at.x() == 0 && at.z() == 0 ? 0 : Sweep.step(0.1 + 0.8 * (Math.atan2(at.x(), at.z()) + Math.PI) / (2 * Math.PI) + 0.05 * (at.y() + 2));
    }
    /** Changes the lamps of one step of a {@link Sweep} in a whole structure. */
    void light(ServerLevel level, BlockPos core, Direction facing, int step, Glow glow) {
        for (Plan.Place p : plan.places()) {
            if (p.part() == 0 || step(p.at()) != step) continue;
            BlockPos at = at(core, facing, p.at());
            BlockState now = level.getBlockState(at);
            if (now.is(frame.get()) && Glow.of(now) != glow) level.setBlock(at, glow.on(now), 2);
        }
    }

    /** Lets every block show its piece of the model, or itself again, with all lamps as those of the core. */
    void show(ServerLevel level, CoreEntity core, Direction facing, boolean whole) {
        BlockPos middle = core.getBlockPos();
        for (Plan.Place p : plan.places()) {
            if (p.kind() == Plan.Kind.CORE || p.kind() == Plan.Kind.EMPTY) continue;
            BlockPos at = at(middle, facing, p.at());
            if (!level.isLoaded(at)) continue;
            BlockState now = level.getBlockState(at);
            BlockState next;
            if (p.kind() == Plan.Kind.SOCKET && level.getBlockEntity(at) instanceof QuantumPort port) {
                // A port that belongs to another structure is left to that.
                if (!whole && port.whole() != null && port.whole() != core) continue;
                port.whole(whole ? core : null);
                next = now.setValue(MachineBlock.LIT, whole);
            } else if (!now.is(block(p.kind()))) continue;
            else if (p.kind() == Plan.Kind.GLASS) next = now.setValue(ShellBlocks.PART, whole ? ShellBlocks.HIDDEN : 0);
            // So is a frame.
            else next = whole ? frame.get().showing(p.part(), facing, core.getBlockState()) : middle.equals(frame.get().core(now, at)) ? frame.get().defaultBlockState() : now;
            if (next != now) level.setBlock(at, next, 2);
        }
    }

    /** The core of a structure in which a port or a pane of glass at this place has a use, or null. */
    public static @Nullable CoreEntity near(Level level, BlockPos pos) {
        for (Structure s : values()) for (Plan.Place p : s.plan.places()) {
            if (p.kind() != Plan.Kind.SOCKET && p.kind() != Plan.Kind.GLASS) continue;
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                BlockPos at = core(pos, facing, p.at());
                if (!level.isLoaded(at)) continue;
                BlockState state = level.getBlockState(at);
                if (state.getBlock() instanceof CoreBlock b && b.structure == s && state.getValue(MachineBlock.FACING) == facing && level.getBlockEntity(at) instanceof CoreEntity c) return c;
            }
        }
        return null;
    }
    /** Call when a port or a pane of glass has come or gone. */
    public static void changed(Level level, BlockPos pos) { if (!level.isClientSide() && (Object) near(level, pos) instanceof CoreEntity c) c.look(); }
}
