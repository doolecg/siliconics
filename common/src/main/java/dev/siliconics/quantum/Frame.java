package dev.siliconics.quantum;

import dev.siliconics.Text;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.energy.CapacitorEntity;
import dev.siliconics.energy.Energy;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.States;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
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

    private static boolean shell(IBlockState s) { return States.is(s, Quantum.CASING.get()) || States.is(s, Quantum.GLASS.get()) || States.is(s, Quantum.PORT.get()); }

    /** Reads the blocks round a cryostat, or gives null while some of them are not loaded. */
    static @Nullable Result check(WorldServer level, BlockPos cryostat) {
        if (!loaded(level, cryostat)) return null;
        List<QuantumPort> ports = new ArrayList<>();
        for (BlockPos p : shell(cryostat)) {
            IBlockState state = level.getBlockState(p);
            if (!shell(state)) return new Fault("missing_shell", p.toImmutable());
            if (States.is(state, Quantum.PORT.get())) {
                if (!(level.getTileEntity(p) instanceof QuantumPort port) || port.isInvalid()) return new Fault("no_port", p);
                ports.add(port);
            }
        }
        BlockPos top = cryostat.up(2);
        if (!States.is(level.getBlockState(top), Energy.CAPACITOR.get()) || !(level.getTileEntity(top) instanceof CapacitorEntity capacitor)
                || capacitor.isInvalid()) return new Fault("no_capacitor", top);
        return ports.isEmpty() ? new Fault("no_port", cryostat.down()) : new Whole(List.copyOf(ports), capacitor);
    }

    static boolean loaded(WorldServer level, BlockPos cryostat) {
        int x = cryostat.getX() & 15, z = cryostat.getZ() & 15;
        if (x > 0 && x < 15 && z > 0 && z < 15) return true;
        for (int dx = -1; dx <= 1; dx += 2) for (int dz = -1; dz <= 1; dz += 2) {
            if (!level.isBlockLoaded(cryostat.add(dx, 0, dz))) return false;
        }
        return true;
    }

    /** Every place of the shell, from the floor up. */
    static List<BlockPos> shell(BlockPos cryostat) {
        List<BlockPos> out = new ArrayList<>(42);
        for (int y = LOW; y <= HIGH; y++) for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            if (x != 0 || z != 0 || y == LOW || y == HIGH) out.add(cryostat.add(x, y, z));
        }
        return out;
    }

    /** Lights the seams of the shell, or puts them out. */
    static void show(WorldServer level, BlockPos cryostat, boolean formed) {
        for (BlockPos p : shell(cryostat)) {
            if (!level.isBlockLoaded(p)) continue;
            IBlockState s = level.getBlockState(p);
            var lit = States.hasProperty(s, ShellBlocks.FORMED) ? ShellBlocks.FORMED : States.is(s, Quantum.PORT.get()) ? MachineBlock.LIT : null;
            if (lit != null && s.getValue(lit) != formed) level.setBlockState(p, s.withProperty(lit, formed), 2);
        }
    }

    /** The cryostat whose shell this block belongs to or would belong to, or null. */
    public static @Nullable Cryostat near(World level, BlockPos pos) {
        for (BlockPos p : BlockPos.getAllInBox(pos.add(-1, -HIGH, -1), pos.add(1, -LOW, 1))) {
            if (level.isBlockLoaded(p) && States.is(level.getBlockState(p), Quantum.CRYOSTAT_BLOCK.get()) && level.getTileEntity(p) instanceof Cryostat c) return c;
        }
        return null;
    }

    /** Call when a block a shell may be made of has come or gone. */
    public static void changed(World level, BlockPos pos) {
        if (!level.isRemote && near(level, pos) instanceof Cryostat c) c.look();
    }
}
