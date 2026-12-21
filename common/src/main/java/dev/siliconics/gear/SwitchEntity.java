package dev.siliconics.gear;

import dev.siliconics.sound.Audible;
import dev.siliconics.sound.Sounds;
import dev.siliconics.block.MachineBlock;
import dev.siliconics.block.MachineEntity;
import dev.siliconics.network.NetDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A switch or router standing as a block. */
public final class SwitchEntity extends MachineEntity implements MenuProvider, Audible {
    private final Switch unit;

    SwitchEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, Switch.Model model) {
        super(type, pos, state);
        unit = model == Switch.Model.ROUTER ? new Router(this, 0, this::light) : new Switch(this, 0, model, this::light);
    }

    private void light() {
        if (MachineBlock.lit(this, unit.on())) Sounds.switched(level, getBlockPos(), unit.on(), false, false);
    }
    /** The big switches have fans. The small one and the router make no sound. */
    @Override public void hum(Audible.Voices out) {
        if (!getBlockState().getValue(MachineBlock.LIT)) return;
        Switch.Model model = unit.model();
        if (model == Switch.Model.SWITCH_24) out.add(Sounds.FAN_LOOP, 0.25);
        else if (model == Switch.Model.SWITCH_48) out.add(Sounds.SERVER_LOOP, 0.5);
    }
    public Switch unit() { return unit; }
    @Override protected NetDevice device() { return unit; }
    @Override protected void broken(ServerLevel level, BlockPos pos) { Containers.dropContents(level, pos, unit); }

    @Override public boolean open(ServerPlayer player) { return unit.open(player); }
    @Override public Component getDisplayName() { return unit.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new SwitchMenu(id, inventory, unit); }
}
