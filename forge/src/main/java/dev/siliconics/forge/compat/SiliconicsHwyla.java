package dev.siliconics.forge.compat;

import dev.siliconics.cable.CableEntity;
import dev.siliconics.mc.BlockHitResult;
import dev.siliconics.overlay.Overlays;
import java.util.List;
import mcp.mobius.waila.api.IWailaConfigHandler;
import mcp.mobius.waila.api.IWailaDataAccessor;
import mcp.mobius.waila.api.IWailaDataProvider;
import mcp.mobius.waila.api.IWailaPlugin;
import mcp.mobius.waila.api.IWailaRegistrar;
import mcp.mobius.waila.api.WailaPlugin;
import net.minecraft.block.Block;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Only HWYLA looks for this class, so without it nothing ever loads this. The server writes the lines, because it has the facts and
 * knows who may see the names; the client only shows them.
 */
@WailaPlugin
public final class SiliconicsHwyla implements IWailaPlugin, IWailaDataProvider {
    @Override public void register(IWailaRegistrar registrar) {
        registrar.registerStackProvider(this, CableEntity.class);
        registrar.registerHeadProvider(this, CableEntity.class);
        registrar.registerBodyProvider(this, Block.class);
        registrar.registerNBTProvider(this, TileEntity.class);
    }

    private static ItemStack piece(IWailaDataAccessor at) { return at.getTileEntity() instanceof CableEntity cable ? Overlays.piece(cable, at.getPlayer()) : ItemStack.EMPTY; }
    @Override public ItemStack getWailaStack(IWailaDataAccessor at, IWailaConfigHandler config) { return piece(at); }
    @Override public List<String> getWailaHead(ItemStack stack, List<String> lines, IWailaDataAccessor at, IWailaConfigHandler config) {
        ItemStack piece = piece(at);
        if (!piece.isEmpty() && !lines.isEmpty()) lines.set(0, "§f" + Overlays.name(piece).coded());
        return lines;
    }
    @Override public List<String> getWailaBody(ItemStack stack, List<String> lines, IWailaDataAccessor at, IWailaConfigHandler config) {
        if (Overlays.ours(at.getBlockState())) Lines.read(at.getNBTData()).forEach(line -> lines.add(line.coded()));
        return lines;
    }
    @Override public NBTTagCompound getNBTData(EntityPlayerMP player, TileEntity block, NBTTagCompound tag, World world, BlockPos pos) {
        // HWYLA only says which block it is, and on a cable it matters where one looks.
        if (Overlays.ours(world.getBlockState(pos)) && Lines.looksAt(player) instanceof BlockHitResult hit && hit.getBlockPos().equals(pos)) Lines.write(tag, Overlays.lines(player, hit));
        return tag;
    }
}
