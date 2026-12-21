package dev.siliconics.terminal;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.sound.Sounds;
import dev.siliconics.terminal.WarningMonitorBlock.Alarm;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** A desk monitor that lists everything wrong on its network. It beeps when something new breaks. */
public final class WarningMonitorEntity extends DeskEntity implements MenuProvider {
    private static final int SECOND = 20;

    private List<Warnings.Row> rows = List.of();
    /** The faults at the last look, or null before the first, so that old ones do not beep when the world loads. */
    private @Nullable Set<Warnings.Row> known;

    private final ScreenDevice device = new ScreenDevice(this, 0, this::show) {
        @Override public String kind() { return "siliconics.device.warning_monitor"; }
        @Override public boolean open(ServerPlayer player) { return WarningMonitorEntity.this.open(player); }
        @Override public void joined(Network network) { wake(1); }
        @Override public int work(Network network, long now) {
            look(network);
            return SECOND;
        }
    };

    WarningMonitorEntity(BlockPos pos, BlockState state) { super(Terminals.WARNING_ENTITY.get(), pos, state); }

    public NetDevice monitor() { return device; }
    @Override protected NetDevice device() { return device; }
    public List<Warnings.Row> rows() { return device.network() == null ? List.of() : rows; }

    private void look(Network network) {
        rows = Warnings.of(network, device);
        Set<Warnings.Row> faults = new HashSet<>();
        for (Warnings.Row r : rows) if (r.bad()) faults.add(r);
        if (known != null && !known.containsAll(faults)) Sounds.play(device.level(), getBlockPos(), Sounds.ALERT);
        known = faults;
        show(device.on());
    }

    private void show(boolean on) {
        if (level == null) return;
        Alarm alarm = !on || rows.isEmpty() ? Alarm.NONE : rows.getFirst().bad() ? Alarm.FAULT : Alarm.WARNING;
        BlockState now = getBlockState(), next = now.setValue(MachineBlock.LIT, on).setValue(WarningMonitorBlock.ALARM, alarm);
        if (next != now) level.setBlock(getBlockPos(), next, 3);
    }

    @Override public Component getDisplayName() { return device.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new WarningsMenu(id, inventory, this); }
}
