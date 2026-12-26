package dev.siliconics.terminal;

import dev.siliconics.block.MachineBlock;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** A terminal of any kind as a full block. */
public final class TerminalEntity extends DeskEntity implements MenuProvider {
    private final TerminalDevice terminal;

    private TerminalEntity(MachineBlock.Machine<TerminalEntity> kind, BlockPos pos, BlockState state, TerminalKind screen) {
        super(kind.entity().get(), pos, state);
        terminal = new TerminalDevice(this, 0, screen, on -> MachineBlock.lit(this, on), () -> true);
    }
    static TerminalEntity plain(BlockPos pos, BlockState state) { return new TerminalEntity(Terminals.TERMINAL, pos, state, TerminalKind.PLAIN); }
    static TerminalEntity crafting(BlockPos pos, BlockState state) { return new TerminalEntity(Terminals.CRAFTING_TERMINAL, pos, state, TerminalKind.CRAFTING); }
    static TerminalEntity pattern(BlockPos pos, BlockState state) { return new TerminalEntity(Terminals.PATTERN_TERMINAL, pos, state, TerminalKind.PATTERN); }

    public TerminalDevice terminal() { return terminal; }
    @Override protected NetDevice device() { return terminal; }
    @Override public boolean open(ServerPlayer player) {
        return terminal.show(player, this, buf -> buf.writeEnum(terminal.screen()));
    }
    @Override protected void broken(ServerLevel level, BlockPos pos) {
        for (ItemStack stack : terminal.takeAll()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
    }

    @Override public Component getDisplayName() { return terminal.name(); }
    @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) { return new TerminalMenu(id, inventory, terminal); }
}
