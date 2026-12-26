package dev.siliconics.terminal;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.network.NetDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A desk monitor that shows the craft jobs of its network. */
public final class JobMonitorEntity extends DeskEntity implements MenuProvider {
    /** The screen and the keyboard, facing north. */
    static final VoxelShape SHAPE = net.minecraft.world.phys.shapes.Shapes.or(Block.box(0, 0, 6, 16, 15, 10), Block.box(1, 0, 1, 15, 1, 6));

    private final ScreenDevice device = new ScreenDevice(this, 0, on -> MachineBlock.lit(this, on)) {
        @Override public String kind() { return "siliconics.device.job_monitor"; }
        @Override public boolean open(ServerPlayer player) { return JobMonitorEntity.this.open(player); }
    };

    JobMonitorEntity(BlockPos pos, BlockState state) { super(Terminals.JOB_MONITOR.entity().get(), pos, state); }

    public NetDevice monitor() { return device; }
    @Override protected NetDevice device() { return device; }

    @Override public Component getDisplayName() { return device.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new JobsMenu(id, inventory, this); }
}
