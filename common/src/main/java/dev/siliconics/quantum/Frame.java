package dev.siliconics.quantum;

import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.energy.CapacitorEntity;
import dev.siliconics.energy.Energy;
import dev.siliconics.whole.Glow;
import dev.siliconics.whole.Sweep;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * The shell of a quantum computer: three wide, three deep and five tall. A cryostat with a capacitor on top stands in the
 * middle, and casing, glass and ports close it in on every side.
 */
public final class Frame {
    private Frame() {}

    static final int LOW = -1, HIGH = 3;

    public sealed interface Result {}
    record Whole(List<QuantumPort> ports, CapacitorEntity capacitor) implements Result {}
    /** @param why the end of a translation key */
    public record Fault(String why, BlockPos at) implements Result {
        public Component text() { return Text.of("frame." + why, at.getX(), at.getY(), at.getZ()); }
    }

    private static boolean shell(BlockState s) { return s.is(Quantum.CASING.get()) || s.is(Quantum.GLASS.get()) || s.is(Quantum.PORT.get()); }

    /** Reads the blocks round a cryostat, or gives null while some of them are not loaded. */
    static @Nullable Result check(ServerLevel level, BlockPos cryostat) {
        if (!loaded(level, cryostat)) return null;
        List<QuantumPort> ports = new ArrayList<>();
        for (BlockPos p : shell(cryostat)) {
            BlockState state = level.getBlockState(p);
            if (!shell(state)) return new Fault("missing_shell", p.immutable());
            if (state.is(Quantum.PORT.get())) {
                if (!(level.getBlockEntity(p) instanceof QuantumPort port) || port.isRemoved()) return new Fault("no_port", p);
                ports.add(port);
            }
        }
        BlockPos top = cryostat.above(2);
        if (!level.getBlockState(top).is(Energy.CAPACITOR.get()) || !(level.getBlockEntity(top) instanceof CapacitorEntity capacitor)
                || capacitor.isRemoved()) return new Fault("no_capacitor", top);
        return ports.isEmpty() ? new Fault("no_port", cryostat.below()) : new Whole(List.copyOf(ports), capacitor);
    }

    static boolean loaded(ServerLevel level, BlockPos cryostat) {
        int x = cryostat.getX() & 15, z = cryostat.getZ() & 15;
        if (x > 0 && x < 15 && z > 0 && z < 15) return true;
        for (int dx = -1; dx <= 1; dx += 2) for (int dz = -1; dz <= 1; dz += 2) {
            if (!level.isLoaded(cryostat.offset(dx, 0, dz))) return false;
        }
        return true;
    }

    /** Every place of the shell, from the floor up. */
    static List<BlockPos> shell(BlockPos cryostat) {
        List<BlockPos> out = new ArrayList<>(42);
        for (int y = LOW; y <= HIGH; y++) for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            if (x != 0 || z != 0 || y == LOW || y == HIGH) out.add(cryostat.offset(x, y, z));
        }
        return out;
    }

    private static int step(int y) { return Sweep.step((y - LOW + 0.5) / (HIGH - LOW + 1)); }
    /** The first step from this one on that has lamps, or the last of all. */
    static int next(int step) {
        for (int y = LOW; y < HIGH; y++) if (step(y) >= step) return step(y);
        return step(HIGH);
    }
    /** Changes the lamps of one step of a {@link Sweep}, from the floor up. The cryostat itself has changed already. */
    static void light(ServerLevel level, BlockPos cryostat, int step, Glow glow) {
        for (BlockPos p : shell(cryostat)) {
            if (step(p.getY() - cryostat.getY()) != step || !level.isLoaded(p)) continue;
            BlockState s = level.getBlockState(p);
            if (s.hasProperty(ShellBlocks.PART)) set(level, p, s, glow.on(s));
        }
    }

    /** Lets every block show its piece of the finished computer, or itself again, with all lamps as those of the cryostat. */
    static void show(ServerLevel level, BlockPos cryostat, boolean formed) {
        BlockState core = level.getBlockState(cryostat);
        Glow glow = formed && core.is(Quantum.CRYOSTAT_BLOCK.get()) ? Glow.of(core) : Glow.OFF;
        List<BlockPos> shell = shell(cryostat);
        for (int i = 0; i < shell.size(); i++) {
            BlockPos p = shell.get(i);
            if (!level.isLoaded(p)) continue;
            BlockState s = level.getBlockState(p);
            // A port shows itself wherever it stands.
            if (s.hasProperty(ShellBlocks.PART)) set(level, p, s, glow.on(s.setValue(ShellBlocks.PART, formed ? i + 1 : 0)));
            else if (s.is(Quantum.PORT.get())) set(level, p, s, s.setValue(MachineBlock.LIT, formed));
        }
        for (int y = 0; y < HIGH; y++) {
            BlockPos p = cryostat.above(y);
            BlockState s = level.getBlockState(p);
            if (!s.hasProperty(ShellBlocks.FORMED)) continue;
            BlockState next = s.setValue(ShellBlocks.FORMED, formed);
            set(level, p, s, y == 1 && s.is(Quantum.CRYOSTAT_BLOCK.get()) ? glow.on(next) : next);
        }
    }
    private static void set(ServerLevel level, BlockPos pos, BlockState now, BlockState next) { if (now != next) level.setBlock(pos, next, 2); }

    /** The cryostat whose shell this block belongs to or would belong to, or null. */
    public static @Nullable Cryostat near(Level level, BlockPos pos) {
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, -HIGH, -1), pos.offset(1, -LOW, 1))) {
            if (level.isLoaded(p) && level.getBlockState(p).is(Quantum.CRYOSTAT_BLOCK.get()) && level.getBlockEntity(p) instanceof Cryostat c) return c;
        }
        return null;
    }

    /** Call when a block a shell may be made of has come or gone. */
    public static void changed(Level level, BlockPos pos) {
        if (!level.isClientSide() && (Object) near(level, pos) instanceof Cryostat c) c.look();
    }
}
