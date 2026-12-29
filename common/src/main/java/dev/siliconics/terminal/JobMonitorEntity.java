package dev.siliconics.terminal;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.mc.Shapes;
import dev.siliconics.mc.States;
import dev.siliconics.mc.VoxelShape;
import dev.siliconics.network.NetDevice;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.util.math.BlockPos;
import org.jspecify.annotations.Nullable;

/** A desk monitor that shows the craft jobs of its network. */
public final class JobMonitorEntity extends DeskEntity implements MenuProvider {
    /** The screen and the keyboard, facing north. */
    static final VoxelShape SHAPE = Shapes.or(States.box(0, 0, 6, 16, 15, 10), States.box(1, 0, 1, 15, 1, 6));

    private final ScreenDevice device = new ScreenDevice(this, 0, on -> MachineBlock.lit(this, on)) {
        @Override public String kind() { return "siliconics.device.job_monitor"; }
        @Override public boolean open(EntityPlayerMP player) { return JobMonitorEntity.this.open(player); }
    };

    /** For the game, which makes one this way when it reads a chunk. */
    public JobMonitorEntity() { this(BlockPos.ORIGIN, null); }
    JobMonitorEntity(BlockPos pos, @Nullable IBlockState state) { super(Terminals.JOB_MONITOR.entity().get(), pos, state); }

    public NetDevice monitor() { return device; }
    @Override protected NetDevice device() { return device; }

    @Override public Component title() { return device.name(); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new JobsMenu(id, inventory, this); }
}
