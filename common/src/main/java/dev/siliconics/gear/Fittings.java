package dev.siliconics.gear;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.CableType;
import dev.siliconics.core.net.Role;
import dev.siliconics.core.net.Run;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import net.minecraft.block.state.IBlockState;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/** The blocks that sit in the middle of a cable: power injector, repeater and wall socket. */
public final class Fittings {
    private Fittings() {}

    /** Two ports that traffic passes straight through. */
    private abstract static class Passage extends NetDevice {
        private final String name;

        Passage(TileEntity host, String name) { super(host, 0); this.name = name; }

        @Override public String kind() { return "siliconics.device." + name; }
        @Override public Role role() { return Role.SWITCH; }
        @Override public int ports() { return 2; }
    }

    /** Takes power from a power cable or from a neighbour, and adds it to the copper cable plugged into it or passing it. */
    public static final class InjectorEntity extends MachineEntity implements Faces.Energy {
        private final Buffer energy = new Buffer(2_000, this::markDirty);
        private final NetDevice device = new Passage(this, "power_injector") {
            @Override public int powerPorts() { return POWER_SOCKETS; }
            @Override public EnergyPort source() { return energy.stored() > 0 ? energy : null; }
            @Override public double copperBoost() { return Gear.INJECTOR_WATTS.get(); }
        };

        public InjectorEntity() { this(BlockPos.ORIGIN, null); }
        InjectorEntity(BlockPos pos, @Nullable IBlockState state) { super(Gear.INJECTOR.entity().get(), pos, state); }

        @Override protected NetDevice device() { return device; }
        @Override public @Nullable EnergyPort energyAt(@Nullable EnumFacing side) { return energy.intake(); }
        @Override protected void save(ValueOutput out) { energy.save(out); }
        @Override protected void load(ValueInput in) { energy.load(in); }
    }

    /** Each side of a repeater is a run of its own, so each may be as long as its cable allows. */
    public static final class RepeaterEntity extends MachineEntity {
        private final NetDevice device = new Passage(this, "repeater") {
            @Override public boolean tappable() { return false; }
        };

        public RepeaterEntity() { this(BlockPos.ORIGIN, null); }
        RepeaterEntity(BlockPos pos, @Nullable IBlockState state) { super(Gear.REPEATER.entity().get(), pos, state); }

        @Override protected NetDevice device() { return device; }
    }

    /** Passes one cable, of data or of power, from the front of a wall to the back of it. */
    public static final class SocketEntity extends MachineEntity {
        private final NetDevice device = new Passage(this, "wall_socket") {
            @Override public int powerPorts() { return 2; }
            @Override public boolean takesFibre(int port) { return true; }
            @Override public boolean tappable() { return false; }
            @Override public boolean passesCable() { return true; }
            @Override public boolean accepts(CableType type) {
                for (Run r : networks().graph().runsOf(id())) if (r.type() != type) return false;
                return true;
            }
        };

        public SocketEntity() { this(BlockPos.ORIGIN, null); }
        SocketEntity(BlockPos pos, @Nullable IBlockState state) { super(Gear.WALL_SOCKET.entity().get(), pos, state); }

        @Override protected NetDevice device() { return device; }
        @Override public @Nullable NetDevice deviceAt(EnumFacing side, double y) {
            return side.getAxis() == getBlockState().getValue(MachineBlock.FACING).getAxis() ? device : null;
        }
    }
}
