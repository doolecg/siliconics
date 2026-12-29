package dev.siliconics.terminal;

import dev.siliconics.block.MachineBlock;
import dev.siliconics.mc.Component;
import dev.siliconics.mc.Containers;
import dev.siliconics.mc.MenuProvider;
import dev.siliconics.network.NetDevice;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.Container;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** A terminal of any kind as a full block. */
public class TerminalEntity extends DeskEntity implements MenuProvider {
    private final TerminalDevice terminal;

    private TerminalEntity(MachineBlock.Machine<TerminalEntity> kind, BlockPos pos, @Nullable IBlockState state, TerminalKind screen) {
        super(kind.entity().get(), pos, state);
        terminal = new TerminalDevice(this, 0, screen, on -> MachineBlock.lit(this, on), () -> true);
    }
    /** The game tells kinds of block entities apart by their classes, so each terminal has one. */
    public static final class Plain extends TerminalEntity { public Plain() { this(BlockPos.ORIGIN, null); } Plain(BlockPos pos, @Nullable IBlockState state) { super(Terminals.TERMINAL, pos, state, TerminalKind.PLAIN); } }
    public static final class Crafting extends TerminalEntity { public Crafting() { this(BlockPos.ORIGIN, null); } Crafting(BlockPos pos, @Nullable IBlockState state) { super(Terminals.CRAFTING_TERMINAL, pos, state, TerminalKind.CRAFTING); } }
    public static final class Pattern extends TerminalEntity { public Pattern() { this(BlockPos.ORIGIN, null); } Pattern(BlockPos pos, @Nullable IBlockState state) { super(Terminals.PATTERN_TERMINAL, pos, state, TerminalKind.PATTERN); } }

    public TerminalDevice terminal() { return terminal; }
    @Override protected NetDevice device() { return terminal; }
    @Override public boolean open(EntityPlayerMP player) {
        return terminal.show(player, this, buf -> buf.writeEnum(terminal.screen()));
    }
    @Override protected void broken(WorldServer level, BlockPos pos) {
        for (ItemStack stack : terminal.takeAll()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
    }

    @Override public Component title() { return terminal.name(); }
    @Override public Container createMenu(int id, InventoryPlayer inventory, EntityPlayer player) { return new TerminalMenu(id, inventory, terminal); }
}
