package dev.siliconics.nas;

import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import dev.siliconics.block.BoxSource;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.ModelBox;
import dev.siliconics.network.NetDevice;
import dev.siliconics.platform.Buffer;
import dev.siliconics.platform.EnergyPort;
import dev.siliconics.platform.Faces;
import java.util.Collections;
import java.util.List;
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

/** The block of a 4, 8 or 12 bay NAS. */
public final class NasEntity extends MachineEntity implements MenuProvider, Faces.Energy, Audible, BoxSource {
    private final Buffer energy = new Buffer(10_000, this::setChanged);
    private final Nas nas;
    /** What a client needs for the sound. */
    private boolean disks, rebuilding;
    /** The bay lamps as last sent. */
    private List<Nas.Light> lights;

    NasEntity(int bays, BlockPos pos, BlockState state) {
        super(NasFeature.block(bays).entity().get(), pos, state);
        lights = Collections.nCopies(bays, Nas.Light.EMPTY);
        nas = new Nas(this, 0, bays, this::show) {
            @Override public @Nullable EnergyPort source() { return energy.stored() > 0 ? energy : null; }
            @Override public boolean open(ServerPlayer player) { return NasEntity.this.open(player); }
        };
    }

    private void show() {
        boolean on = nas.on(), spins = nas.hardDrives();
        if (MachineBlock.lit(this, on)) Sounds.switched(level, getBlockPos(), on, true, spins);
        if (spins != disks || nas.rebuilding() != rebuilding || !nas.lights().equals(lights)) {
            lights = nas.lights();
            disks = spins;
            rebuilding = nas.rebuilding();
            sync();
        }
    }

    @Override public void hum(Audible.Voices out) {
        if (!getBlockState().getValue(MachineBlock.LIT)) return;
        out.add(nas.bays() > 8 ? Sounds.SERVER_LOOP : Sounds.NAS_LOOP, rebuilding ? 1 : 0.25);
        if (disks) out.add(Sounds.DRIVE_LOOP, 0);
    }

    @Override protected void saveLook(ValueOutput out) {
        out.putBoolean("disks", disks);
        out.putBoolean("rebuilding", rebuilding);
        out.store("lights", NasLook.LIGHTS, lights);
    }
    @Override protected void loadLook(ValueInput in) {
        disks = in.getBooleanOr("disks", false);
        rebuilding = in.getBooleanOr("rebuilding", false);
        in.read("lights", NasLook.LIGHTS).filter(l -> l.size() == nas.bays()).ifPresent(l -> lights = l);
        if (level != null && level.isClientSide()) level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), 8);
    }
    @Override public List<ModelBox> boxes() { return NasLook.boxes(lights, getBlockState().getValue(MachineBlock.LIT), getBlockState().getValue(MachineBlock.FACING)); }
    public Nas nas() { return nas; }
    @Override protected NetDevice device() { return nas; }
    @Override public @Nullable EnergyPort energyAt(@Nullable Direction side) { return energy.intake(); }

    @Override protected void save(ValueOutput out) { energy.save(out); }
    @Override protected void load(ValueInput in) { energy.load(in); }
    @Override protected void breaking(ServerLevel level) { nas.release(); }
    @Override protected void broken(ServerLevel level, BlockPos pos) { Containers.dropContents(level, pos, nas); }

    @Override public Component getDisplayName() { return nas.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new NasMenu(id, inventory, nas); }
}
