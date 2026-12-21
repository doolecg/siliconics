package dev.siliconics.quantum;

import dev.siliconics.Text;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.CableType;
import dev.siliconics.core.net.Role;
import dev.siliconics.network.NetDevice;
import dev.siliconics.overlay.Look;
import dev.siliconics.overlay.Overlay;
import dev.siliconics.platform.Faces;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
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
        @Override public List<NetDevice> powerLinks() { return core == null || core.isRemoved() ? List.of() : List.of(core.link()); }
        @Override public void attached() { Frame.changed(level(), pos()); }
        @Override public boolean open(ServerPlayer player) { return core != null && core.open(player); }
    };

    QuantumPort(BlockPos pos, BlockState state) { super(Quantum.PORT_TYPE.get(), pos, state); }

    @Override public void lines(Look look, Consumer<Component> out) {
        if (core == null) { out.accept(Text.of("quantum.broken")); return; }
        out.accept(core.state());
        if (core.totalQubits() > 0) out.accept(Text.of("overlay.qubits", core.totalQubits()));
        out.accept(Text.of("overlay.coolant", Text.count(core.coolant()), Text.count(Quantum.COOLANT_TANK.get())));
    }

    /** Pipes bring cooling water in here. It is always there, because pipes remember whether a side takes fluid. */
    @Override public Faces.Intake intakeAt(@Nullable Direction side) {
        return (key, amount, commit) -> core == null || core.isRemoved() ? 0 : core.intake(key, amount, commit);
    }

    @Override public NetDevice device() { return device; }
    @Override protected void broken(ServerLevel level, BlockPos pos) { Frame.changed(level, pos); }
    @Override protected void save(ValueOutput out) { out.putInt("bridge", bridge); }
    @Override protected void load(ValueInput in) { bridge = in.getIntOr("bridge", 0); }
}
