package dev.siliconics.gear;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.mc.BlockEntityType;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.network.NetDevice;
import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** A switch or router standing as a block. */
public class SwitchEntity extends MachineEntity implements MenuProvider, Audible {
    private final Switch unit;

    /** The game tells kinds of block entities apart by their classes, so each model has one. */
    public static final class Eight extends SwitchEntity { public Eight() { this(BlockPos.ORIGIN, null); } Eight(BlockPos pos, @Nullable IBlockState state) { super(Gear.SWITCH_8.entity().get(), pos, state, Switch.Model.SWITCH_8); } }
    public static final class TwentyFour extends SwitchEntity { public TwentyFour() { this(BlockPos.ORIGIN, null); } TwentyFour(BlockPos pos, @Nullable IBlockState state) { super(Gear.SWITCH_24.entity().get(), pos, state, Switch.Model.SWITCH_24); } }
    public static final class Routing extends SwitchEntity { public Routing() { this(BlockPos.ORIGIN, null); } Routing(BlockPos pos, @Nullable IBlockState state) { super(Gear.ROUTER.entity().get(), pos, state, Switch.Model.ROUTER); } }

    private SwitchEntity(BlockEntityType<?> type, BlockPos pos, @Nullable IBlockState state, Switch.Model model) {
        super(type, pos, state);
        unit = model == Switch.Model.ROUTER ? new Router(this, 0, this::light) : new Switch(this, 0, model, this::light);
    }

    private void light() {
        if (MachineBlock.lit(this, unit.on())) Sounds.switched(world, getPos(), unit.on(), false, false);
    }
    @Override public void hum(Audible.Voices out) { if (getBlockState().getValue(MachineBlock.LIT)) out.add(Sounds.SWITCH_LOOP, Sounds.AS_MADE); }
    public Switch unit() { return unit; }
    @Override protected NetDevice device() { return unit; }
    @Override protected void broken(WorldServer level, BlockPos pos) { Containers.dropContents(level, pos, unit); }

    @Override public boolean open(EntityPlayerMP player) { return unit.open(player); }
    @Override public Component title() { return unit.name(); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new SwitchMenu(id, inventory, unit); }
}
