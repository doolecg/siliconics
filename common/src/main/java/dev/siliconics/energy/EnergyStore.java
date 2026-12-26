package dev.siliconics.energy;

import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.CableType;
import dev.siliconics.core.sound.Hums;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.Faces;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;

/**
 * Takes what the other sources on its power cable have to spare and gives it back when they fall short. Stores that touch share
 * their cables. The power grid and other mods move the energy.
 */
public abstract class EnergyStore extends MachineEntity implements MenuProvider, Faces.Energy {
    private static final int MOST_SHARED = 512;

    protected EnergyStore(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    /** All it holds, without any limit on how fast that moves. */
    public abstract Buffer energy();
    /** What this block adds when the stores that touch are counted: stored, and capacity. */
    abstract long[] stake();
    /** Whether something else has its energy to itself, so that it shares no cables. */
    protected boolean taken() { return false; }

    /** The store as the power grid sees it. */
    protected abstract class GridCell extends NetDevice {
        GridCell() { super(EnergyStore.this, 0); }
        @Override public String kind() { return getBlockState().getBlock().getDescriptionId(); }
        @Override public int ports() { return 0; }
        @Override public int powerPorts() { return POWER_SOCKETS; }
        @Override public boolean accepts(CableType type) { return true; }
        @Override public boolean copperFed() { return false; }
        @Override public boolean open(ServerPlayer player) { return EnergyStore.this.open(player); }
    }

    @Override protected abstract NetDevice device();
    public NetDevice cell() { return device(); }

    /** The stores that touch this one and are on the power grid. */
    protected final List<EnergyStore> beside() {
        List<EnergyStore> out = new ArrayList<>(6);
        if (level != null && !taken()) for (Direction d : Direction.values()) {
            BlockPos at = getBlockPos().relative(d);
            if (level.isLoaded(at) && level.getBlockEntity(at) instanceof EnergyStore s && s.device().id() != 0 && !s.taken()) out.add(s);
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

    @Override public Component getDisplayName() { return device().name(); }
}
