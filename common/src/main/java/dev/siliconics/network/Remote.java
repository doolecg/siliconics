package dev.siliconics.network;

import dev.siliconics.core.security.Right;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Screens opened from the network map, which stay open however far the player is from the block. A menu that may be opened this
 * way asks {@link #stillValid}, and lets things be taken out only while the player is {@link #near}.
 */
public final class Remote {
    /** For each player, the number of the menu the map opened. */
    private static final Map<Player, Integer> OPENED = new WeakHashMap<>();

    private Remote() {}

    public static boolean near(Player player, BlockEntity host) { return Container.stillValidBlockEntity(host, player); }

    /** Opens the screen of a device for a player who is somewhere else. The caller has checked that they may. */
    public static void open(ServerPlayer player, NetDevice d) {
        if (d.open(player) && player.containerMenu != player.inventoryMenu) OPENED.put(player, player.containerMenu.containerId);
    }

    /** Goes from one screen of a device to another, which stays open from afar if the first one did. */
    public static void turn(ServerPlayer player, BooleanSupplier open) {
        Integer menu = OPENED.get(player);
        boolean far = menu != null && menu == player.containerMenu.containerId;
        if (open.getAsBoolean() && far && player.containerMenu != player.inventoryMenu) OPENED.put(player, player.containerMenu.containerId);
    }

    public static boolean stillValid(Player player, NetDevice d) {
        // A device without an id is gone, even if its block, a rack, still stands.
        if (d.host.isRemoved() || d.id() == 0) return false;
        // Also for someone beside it, whose right may have been taken away since the screen opened.
        if (!d.networks().allows(player, d.id(), Right.VIEW)) return false;
        if (near(player, d.host)) return true;
        Integer menu = OPENED.get(player);
        return menu != null && menu == player.containerMenu.containerId;
    }
}
