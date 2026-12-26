package dev.siliconics.computer;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.sound.Hums;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/** A desktop computer. It takes power from a power cable, or straight from any block that gives FE. */
public final class TowerCase extends MachineEntity implements MenuProvider, Faces.Energy, Audible {
    private final Buffer energy = new Buffer(2_000, this::setChanged);
    /** What a client needs for the sound: the load step and whether there are hard drives. */
    private int hum;
    private boolean disks;
    private final Computer computer = new Computer(this, 0, this::show) {
        @Override public EnergyPort source() { return energy.stored() > 0 ? energy : null; }
        @Override public boolean open(ServerPlayer player) { return TowerCase.this.open(player); }
    };

    public TowerCase(BlockPos pos, BlockState state) { super(Hardware.TOWER.entity().get(), pos, state); }

    private void show() {
        boolean on = computer.on(), spins = computer.hardDrives();
        if (MachineBlock.lit(this, on)) Sounds.switched(level, getBlockPos(), on, true, spins);
        if (computer.humStep() != hum || spins != disks) {
            hum = computer.humStep();
            disks = spins;
            sync();
        }
    }

    @Override public void hum(Audible.Voices out) {
        if (!getBlockState().getValue(MachineBlock.LIT)) return;
        out.add(Sounds.FAN_LOOP, Hums.load(hum));
        // From half load on it is heard to calculate.
        if (hum >= 2) out.add(Sounds.COMPUTE_LOOP, Hums.load(hum));
        if (disks) out.add(Sounds.DRIVE_LOOP, 0);
    }

    @Override protected void saveLook(ValueOutput out) { out.putInt("hum", hum); out.putBoolean("disks", disks); }
    @Override protected void loadLook(ValueInput in) { hum = in.getIntOr("hum", 0); disks = in.getBooleanOr("disks", false); }
    public Computer computer() { return computer; }
    @Override protected NetDevice device() { return computer; }
    @Override public @Nullable EnergyPort energyAt(@Nullable Direction side) { return energy.intake(); }

    @Override protected void save(ValueOutput out) { energy.save(out); }
    @Override protected void load(ValueInput in) { energy.load(in); }
    @Override protected void breaking(ServerLevel level) { computer.release(); }
    @Override protected void broken(ServerLevel level, BlockPos pos) { Containers.dropContents(level, pos, computer); }

    @Override public Component getDisplayName() { return computer.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return computer.menu(id, inventory); }
}
