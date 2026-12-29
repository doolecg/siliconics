package dev.siliconics.nas;

import dev.siliconics.block.BoxSource;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.block.ModelBox;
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
import java.util.Collections;
import java.util.List;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** The block of a 4, 8 or 12 bay NAS. */
public class NasEntity extends MachineEntity implements MenuProvider, Faces.Energy, Audible, BoxSource {
    private final Buffer energy = new Buffer(10_000, this::markDirty);
    private final Nas nas;
    /** What a client needs for the sound. */
    private boolean disks, rebuilding;
    /** The bay lamps as last sent. */
    private List<Nas.Light> lights;

    /** The game tells kinds of block entities apart by their classes, so each size has one. */
    public static final class Four extends NasEntity { public Four() { this(BlockPos.ORIGIN, null); } Four(BlockPos pos, @Nullable IBlockState state) { super(4, pos, state); } }
    public static final class Eight extends NasEntity { public Eight() { this(BlockPos.ORIGIN, null); } Eight(BlockPos pos, @Nullable IBlockState state) { super(8, pos, state); } }
    public static final class Twelve extends NasEntity { public Twelve() { this(BlockPos.ORIGIN, null); } Twelve(BlockPos pos, @Nullable IBlockState state) { super(12, pos, state); } }

    private NasEntity(int bays, BlockPos pos, @Nullable IBlockState state) {
        super(NasFeature.block(bays).entity().get(), pos, state);
        lights = Collections.nCopies(bays, Nas.Light.EMPTY);
        nas = new Nas(this, 0, bays, this::show) {
            @Override public @Nullable EnergyPort source() { return energy.stored() > 0 ? energy : null; }
            @Override public boolean open(EntityPlayerMP player) { return NasEntity.this.open(player); }
        };
    }

    private void show() {
        boolean on = nas.on(), spins = nas.hardDrives();
        if (MachineBlock.lit(this, on)) Sounds.switched(world, getPos(), on, true, spins);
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
        if (world != null && world.isRemote) world.notifyBlockUpdate(getPos(), getBlockState(), getBlockState(), 8);
    }
    @Override public List<ModelBox> boxes() { return NasLook.boxes(lights, getBlockState().getValue(MachineBlock.LIT), getBlockState().getValue(MachineBlock.FACING)); }
    public Nas nas() { return nas; }
    @Override protected NetDevice device() { return nas; }
    @Override public @Nullable EnergyPort energyAt(@Nullable EnumFacing side) { return energy.intake(); }

    @Override protected void save(ValueOutput out) { energy.save(out); }
    @Override protected void load(ValueInput in) { energy.load(in); }
    @Override protected void breaking(WorldServer level) { nas.release(); }
    @Override protected void broken(WorldServer level, BlockPos pos) { Containers.dropContents(level, pos, nas); }

    @Override public Component title() { return nas.name(); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new NasMenu(id, inventory, nas); }
}
