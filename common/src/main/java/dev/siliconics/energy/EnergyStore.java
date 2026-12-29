package dev.siliconics.energy;

import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.CableType;
import dev.siliconics.core.sound.Hums;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.Faces;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;

/**
 * Takes what the other sources on its power cable have to spare and gives it back when they fall short. Stores that touch share
 * their cables. The power grid and other mods move the energy.
 */
public abstract class EnergyStore extends MachineEntity implements MenuProvider, Faces.Energy {
    private static final int MOST_SHARED = 512;

    protected EnergyStore(BlockEntityType<?> type, BlockPos pos, IBlockState state) { super(type, pos, state); }

    /** All it holds, without any limit on how fast that moves. */
    public abstract Buffer energy();
    /** What this block adds when the stores that touch are counted: stored, and capacity. */
    abstract long[] stake();
    /** Whether something else has its energy to itself, so that it shares no cables. */
    protected boolean taken() { return false; }

    /** The store as the power grid sees it. */
    protected abstract class GridCell extends NetDevice {
        GridCell() { super(EnergyStore.this, 0); }
        @Override public String kind() { return getBlockState().getBlock().getTranslationKey(); }
        @Override public int ports() { return 0; }
        @Override public int powerPorts() { return POWER_SOCKETS; }
        @Override public boolean accepts(CableType type) { return true; }
        @Override public boolean copperFed() { return false; }
        @Override public boolean open(EntityPlayerMP player) { return EnergyStore.this.open(player); }
    }

    @Override protected abstract NetDevice device();
    public NetDevice cell() { return device(); }

    /** The stores that touch this one and are on the power grid. */
    protected final List<EnergyStore> beside() {
        List<EnergyStore> out = new ArrayList<>(6);
        if (world != null && !taken()) for (EnumFacing d : EnumFacing.values()) {
            BlockPos at = getPos().offset(d);
            if (world.isBlockLoaded(at) && world.getTileEntity(at) instanceof EnergyStore s && s.device().id() != 0 && !s.taken()) out.add(s);
        }
        return out;
    }
    /** This store and every one that touches it, directly or through others. */
    final Set<EnergyStore> shared() {
        Set<EnergyStore> found = new LinkedHashSet<>(Set.of(this));
        ArrayDeque<EnergyStore> todo = new ArrayDeque<>(found);
        while (!todo.isEmpty() && found.size() < MOST_SHARED) for (EnergyStore s : todo.remove().beside()) if (found.add(s)) todo.add(s);
        return found;
    }

    /** The load step of the hum of a store that moves this much of the most it can, from what came in and went out. */
    static int humStep(int sent, long[] rates, long most) {
        long moving = rates[0] + rates[1];
        // A trickle is heard too.
        return Hums.step(sent, moving == 0 ? 0 : Math.max(0.25, (double) moving / most));
    }

    @Override public Component title() { return device().name(); }
}
