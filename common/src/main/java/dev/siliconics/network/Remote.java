package dev.siliconics.network;

import dev.siliconics.core.security.Right;
import dev.siliconics.mc.Containers;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.tileentity.TileEntity;

/**
 * Screens opened from the network map, which stay open however far the player is from the block. A menu that may be opened this
 * way asks {@link #stillValid}, and lets things be taken out only while the player is {@link #near}.
 */
public final class Remote {
    /** For each player, the number of the menu the map opened. */
    private static final Map<EntityPlayer, Integer> OPENED = new WeakHashMap<>();

    private Remote() {}

    public static boolean near(EntityPlayer player, TileEntity host) { return Containers.stillValidBlockEntity(host, player); }

    /** Opens the screen of a device for a player who is somewhere else. The caller has checked that they may. */
    public static void open(EntityPlayerMP player, NetDevice d) {
        if (d.open(player) && player.openContainer != player.inventoryContainer) OPENED.put(player, player.openContainer.windowId);
    }

    /** Goes from one screen of a device to another, which stays open from afar if the first one did. */
    public static void turn(EntityPlayerMP player, BooleanSupplier open) {
        Integer menu = OPENED.get(player);
        boolean far = menu != null && menu == player.openContainer.windowId;
        if (open.getAsBoolean() && far && player.openContainer != player.inventoryContainer) OPENED.put(player, player.openContainer.windowId);
    }

    public static boolean stillValid(EntityPlayer player, NetDevice d) {
        // A device without an id is gone, even if its block, a rack, still stands.
        if (d.host.isInvalid() || d.id() == 0) return false;
        if (near(player, d.host)) return true;
        Integer menu = OPENED.get(player);
        return menu != null && menu == player.openContainer.windowId && d.networks().allows(player, d.id(), Right.VIEW);
    }
}
