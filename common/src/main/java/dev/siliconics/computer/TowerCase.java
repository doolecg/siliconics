package dev.siliconics.computer;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.core.sound.Hums;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.ValueInput;
import dev.siliconics.mc.ValueOutput;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** A desktop computer. It takes power from a power cable, or straight from any block that gives FE. */
public final class TowerCase extends MachineEntity implements MenuProvider, Faces.Energy, Audible {
    private final Buffer energy = new Buffer(2_000, this::markDirty);
    /** What a client needs for the sound: the load step and whether there are hard drives. */
    private int hum;
    private boolean disks;
    private final Computer computer = new Computer(this, 0, this::show) {
        @Override public EnergyPort source() { return energy.stored() > 0 ? energy : null; }
        @Override public boolean open(EntityPlayerMP player) { return TowerCase.this.open(player); }
    };

    /** For the game, which makes one this way when it reads a chunk. */
    public TowerCase() { this(BlockPos.ORIGIN, null); }
    public TowerCase(BlockPos pos, @Nullable IBlockState state) { super(Hardware.TOWER.entity().get(), pos, state); }

    private void show() {
        boolean on = computer.on(), spins = computer.hardDrives();
        if (MachineBlock.lit(this, on)) Sounds.switched(world, getPos(), on, true, spins);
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
    @Override public @Nullable EnergyPort energyAt(@Nullable EnumFacing side) { return energy.intake(); }

    @Override protected void save(ValueOutput out) { energy.save(out); }
    @Override protected void load(ValueInput in) { energy.load(in); }
    @Override protected void breaking(WorldServer level) { computer.release(); }
    @Override protected void broken(WorldServer level, BlockPos pos) { Containers.dropContents(level, pos, computer); }

    @Override public Component title() { return computer.name(); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return computer.menu(id, inventory); }
}
