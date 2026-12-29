package dev.siliconics.security;

import dev.siliconics.Config;
import dev.siliconics.cable.CableEntity;
import dev.siliconics.cable.CablePart;
import dev.siliconics.cable.Strand;
import dev.siliconics.core.security.Right;
import dev.siliconics.network.DeviceHost;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import dev.siliconics.network.RunInfo;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.entity.player.EntityPlayerMP;

/** Who may take apart the cables and devices of a network. */
public final class Protection {
    public static final Config.Option<Boolean> PROTECT = Config.flag("security.protectBlocks", true,
            "Only players with the right to rewire may break cables and devices of a network that has an owner.");

    private Protection() {}

    public static boolean protects() { return PROTECT.get(); }

    /** Loads this class, so its setting is declared before the config files are built. */
    static void register() {}

    /** Whether a player may break a block that holds devices. */
    public static boolean mayBreak(EntityPlayerMP player, DeviceHost host) {
        if (!protects()) return true;
        List<NetDevice> devices = new ArrayList<>();
        host.devices(devices::add);
        Networks n = Networks.of(player.world.getMinecraftServer());
        return devices.stream().allMatch(d -> n.allows(player, d.id(), Right.REWIRE));
    }

    /** Whether a player may rewire every network that runs through or sits on a cable block. */
    public static boolean mayRewire(EntityPlayerMP player, CableEntity cable) {
        if (!mayRewireCables(player, cable)) return false;
        Networks n = Networks.of(player.world.getMinecraftServer());
        for (CablePart p : cable.parts()) if (!n.allows(player, p.device().id(), Right.REWIRE)) return false;
        return true;
    }

    /** The same for the cables alone, whatever is fastened to the block. */
    static boolean mayRewireCables(EntityPlayerMP player, CableEntity cable) {
        Networks n = Networks.of(player.world.getMinecraftServer());
        for (Strand s : cable.strands()) {
            RunInfo run = n.run(s.run());
            if (run != null && !n.allows(player, run.plugs().getFirst().device(), Right.REWIRE)) return false;
        }
        return true;
    }
}
