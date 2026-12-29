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
import dev.siliconics.platform.Faces;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** Where data and heavy power cables enter a quantum computer. */
public final class QuantumPort extends MachineEntity implements Overlay, Faces.Intakes {
    private static final int DATA = 4;

    /** The computer this port is part of while its shell is whole. */
    @Nullable Cryostat core;
    /** The id of the join to the first port of the computer. */
    int bridge;

    private final NetDevice device = new NetDevice(this, 0) {
        @Override public String kind() { return "block.siliconics.quantum_port"; }
        @Override public Role role() { return Role.SWITCH; }
        @Override public int ports() { return DATA; }
        @Override public int powerPorts() { return POWER_SOCKETS; }
        @Override public boolean takesFibre(int port) { return true; }
        @Override public boolean tappable() { return false; }
        /** What the computer draws is too much for a thin power cable. */
        @Override public boolean accepts(CableType type) { return type != CableType.POWER; }
        @Override public List<NetDevice> powerLinks() { return core == null || core.isInvalid() ? List.of() : List.of(core.link()); }
        @Override public void attached() { Frame.changed(level(), pos()); }
        @Override public boolean open(EntityPlayerMP player) { return core != null && core.open(player); }
    };

    /** For the game, which makes one this way when it reads a chunk. */
    public QuantumPort() { this(BlockPos.ORIGIN, null); }
    QuantumPort(BlockPos pos, @Nullable IBlockState state) { super(Quantum.PORT_TYPE.get(), pos, state); }

    @Override public void lines(Look look, Consumer<Component> out) {
        if (core == null) { out.accept(Text.of("quantum.broken")); return; }
        out.accept(core.state());
        if (core.totalQubits() > 0) out.accept(Text.of("overlay.qubits", core.totalQubits()));
        out.accept(Text.of("overlay.coolant", Text.count(core.coolant()), Text.count(Quantum.COOLANT_TANK.get())));
    }

    /** Pipes bring cooling water in here. It is always there, because pipes remember whether a side takes fluid. */
    @Override public Faces.Intake intakeAt(@Nullable EnumFacing side) {
        return (key, amount, commit) -> core == null || core.isInvalid() ? 0 : core.intake(key, amount, commit);
    }

    @Override public NetDevice device() { return device; }
    @Override protected void broken(WorldServer level, BlockPos pos) { Frame.changed(level, pos); }
    @Override protected void save(ValueOutput out) { out.putInt("bridge", bridge); }
    @Override protected void load(ValueInput in) { bridge = in.getIntOr("bridge", 0); }
}
