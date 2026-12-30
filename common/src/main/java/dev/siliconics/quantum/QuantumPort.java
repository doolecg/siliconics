package dev.siliconics.quantum;

import dev.siliconics.Text;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.CableType;
import dev.siliconics.core.net.Role;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.overlay.Look;
import dev.siliconics.overlay.Overlay;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.platform.Platform;
import dev.siliconics.whole.CoreEntity;
import dev.siliconics.whole.ReactorEntity;
import dev.siliconics.whole.Structure;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.EnumFacing;
import net.minecraft.inventory.IInventory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Where data and heavy power cables enter a quantum computer. */
public final class QuantumPort extends MachineEntity implements Overlay, Faces.Intakes, Faces.Energy, Faces.Items {
    private static final int DATA = 4;

    /** The computer this port is part of while its shell is whole. */
    @Nullable Cryostat core;
    /** The id of the join to the first port of the computer. */
    int bridge;
    /** The structure this port is part of while that is whole, if it is not a computer. */
    private @Nullable CoreEntity whole;

    private final NetDevice device = new NetDevice(this, 0) {
        @Override public String kind() { return "block.siliconics.quantum_port"; }
        @Override public Role role() { return Role.SWITCH; }
        @Override public int ports() { return DATA; }
        @Override public int powerPorts() { return POWER_SOCKETS; }
        @Override public boolean takesFibre(int port) { return true; }
        @Override public boolean tappable() { return false; }
        /** What the computer draws is too much for a thin power cable. */
        @Override public boolean accepts(CableType type) { return type != CableType.POWER; }
        @Override public List<NetDevice> powerLinks() { return computer() != null ? List.of(core.link()) : whole() != null ? List.of(whole.device()) : List.of(); }
        @Override public void attached() { told(level(), pos()); }
        @Override public boolean open(EntityPlayerMP player) { return core != null ? core.open(player) : whole() != null && whole.open(player); }
    };

    /** For the game, which makes one this way when it reads a chunk. */
    public QuantumPort() { this(BlockPos.ORIGIN, null); }
    QuantumPort(BlockPos pos, @Nullable IBlockState state) { super(Quantum.PORT_TYPE.get(), pos, state); }

    @Override public void lines(Look look, Consumer<Component> out) {
        if (core == null) {
            if (whole() != null) whole().lines(look, out);
            else out.accept(Text.of("quantum.broken"));
            return;
        }
        out.accept(core.state());
        if (core.totalQubits() > 0) out.accept(Text.of("overlay.qubits", core.totalQubits()));
        out.accept(Text.of("overlay.coolant", Text.count(core.coolant()), Text.count(Quantum.COOLANT_TANK.get())));
    }

    /** Pipes bring cooling water in here. It is there as well before the shell is whole, because pipes remember whether a side takes fluid. */
    @Override public Faces.@Nullable Intake intakeAt(@Nullable EnumFacing side) {
        if (reactor() != null) return null;
        return (key, amount, commit) -> core == null || core.isInvalid() ? 0 : core.intake(key, amount, commit);
    }

    public @Nullable Cryostat computer() { return core == null || core.isInvalid() ? null : core; }
    public @Nullable CoreEntity whole() { return whole == null || whole.isInvalid() ? null : whole; }
    public void whole(@Nullable CoreEntity whole) {
        if (this.whole == whole) return;
        this.whole = whole;
        if (world instanceof WorldServer server) Platform.GET.facesChanged(server, getPos());
    }
    private @Nullable ReactorEntity reactor() { return whole() instanceof ReactorEntity r ? r : null; }
    /** Where the energy of a reactor comes out. */
    @Override public @Nullable EnergyPort energyAt(@Nullable EnumFacing side) { return reactor() == null ? null : reactor().outlet(); }
    /** Where its cells go in and spent ones come out. */
    @Override public @Nullable IInventory itemsAt(@Nullable EnumFacing side) { return reactor(); }

    @Override public NetDevice device() { return device; }
    @Override protected void broken(WorldServer level, BlockPos pos) { told(level, pos); }
    /** Lets what is built round here look at itself again. */
    private static void told(World level, BlockPos pos) { Frame.changed(level, pos); Structure.changed(level, pos); }
    @Override protected void save(ValueOutput out) { out.putInt("bridge", bridge); }
    @Override protected void load(ValueInput in) { bridge = in.getIntOr("bridge", 0); }
}
