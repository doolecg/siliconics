package dev.siliconics.api;

import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.Strand;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.Owned;
import dev.siliconics.network.RunInfo;
import dev.siliconics.rack.RackEntity;
import dev.siliconics.rack.RackTopEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

/**
 * Where other mods start. Find a network with {@link #find}, then read and move its storage and run its craft jobs
 * through the {@link NetworkAccess} it gives. Listen for what happens through {@link SiliconicsEvents}.
 *
 * <p>Only the types in {@code dev.siliconics.api} are stable; everything else in the mod is internal. Server thread
 * only, unless a method says otherwise. Stable.
 */
public final class SiliconicsApi {
    /**
     * The version of this API, as major.minor.patch. The major number goes up when something here changes in a way that
     * breaks callers, the minor number when something is added.
     */
    public static final String VERSION = "1.1.0";

    private SiliconicsApi() {}

    /**
     * The network at a block, acting for a player. The block may be any block of the mod that holds a device, such as a
     * tower case or a NAS, or a cable block, with or without plates and screens on it.
     *
     * <p>A machine without a player of its own can pass a fake player; it then has the rights of that player, and a
     * network with no owner is open to all.
     *
     * @return empty if the block is not loaded, holds no device of a network, or the player may not
     *         {@link Permission#VIEW} that network. The network may still be offline; see {@link NetworkAccess#online}
     * @throws IllegalStateException off the server thread
     */
    public static Optional<NetworkAccess> find(WorldServer level, BlockPos pos, EntityPlayer player) {
        serverThread(level.getMinecraftServer());
        if (!level.isBlockLoaded(pos)) return Optional.empty();
        Networks networks = Networks.of(level.getMinecraftServer());
        long device = device(networks, level.getTileEntity(pos), false);
        if (device == 0 || !networks.allows(player, device, Right.VIEW)) return Optional.empty();
        return Optional.of(new NetworkAccess(networks, device, player));
    }

    private static TileEntity portHost(TileEntity block) {
        if (block instanceof RackTopEntity && block.getWorld() != null
                && block.getWorld().getTileEntity(block.getPos().down()) instanceof RackEntity rack) return rack;
        return block;
    }

    /** Whether a block owned by its placer has a data port or carries data cable. */
    public static boolean hasNetworkPort(TileEntity block) {
        block = portHost(block);
        if (!(block instanceof Owned) || !(block instanceof DeviceHost host)) return false;
        if (block instanceof CableEntity cable && cable.strands().stream().anyMatch(s -> s.type().carriesData())) return true;
        boolean[] port = {false};
        host.devices(d -> port[0] |= d.ports() > 0);
        return port[0];
    }

    /** Looks up a network with the rights of the placer, including while the placer is offline. */
    public static Optional<NetworkAccess> findForPlacer(WorldServer level, TileEntity block) {
        serverThread(level.getMinecraftServer());
        if (!level.isBlockLoaded(block.getPos()) || level.getTileEntity(block.getPos()) != block) return Optional.empty();
        block = portHost(block);
        if (!(block instanceof Owned owned) || !hasNetworkPort(block)) return Optional.empty();
        Networks networks = Networks.of(level.getMinecraftServer());
        long device = device(networks, block, true);
        if (device == 0 || !networks.allows(owned.owner(), device, Right.VIEW)) return Optional.empty();
        return Optional.of(new NetworkAccess(networks, device, owned.owner()));
    }

    /** A device of the block, one in a running network if there is one, else 0. A cable with nothing on it leads to the device its first run plugs into. */
    private static long device(Networks networks, TileEntity be, boolean dataOnly) {
        List<NetDevice> devices = new ArrayList<>();
        if (be instanceof DeviceHost host) host.devices(d -> { if (!dataOnly || d.ports() > 0) devices.add(d); });
        for (NetDevice d : devices) if (d.id() != 0 && d.network() != null) return d.id();
        for (NetDevice d : devices) if (d.id() != 0) return d.id();
        if (be instanceof CableEntity cable) {
            for (Strand s : cable.strands()) {
                if (dataOnly && !s.type().carriesData()) continue;
                RunInfo run = networks.run(s.run());
                if (run != null && !run.plugs().isEmpty()) return run.plugs().getFirst().device();
            }
        }
        return 0;
    }

    static void serverThread(MinecraftServer server) {
        if (!server.isCallingFromMinecraftThread()) throw new IllegalStateException("The Siliconics API was called off the server thread");
    }
}
