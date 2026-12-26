package dev.siliconics.sound;

import dev.siliconics.core.storage.Drive;
import dev.siliconics.core.storage.RaidArray;
import dev.siliconics.core.storage.Vault;
import dev.siliconics.core.storage.Wear;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Networks;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

/** Hard drives tick while what they hold is written or taken. Drives without moving parts are silent. */
final class DriveNoise {
    /** Ticks a machine rests between two seeks, so that a busy network does not rattle without a pause. */
    private static final int REST = 30, LONGEST_REST = 110;
    private static final Map<Long, Long> QUIET_UNTIL = new HashMap<>();

    private DriveNoise() {}

    static void tick(MinecraftServer server) {
        Networks networks = Networks.of(server);
        long now = server.getTickCount();
        for (UUID volume : networks.storage().drainBusy()) {
            NetDevice device = spinning(networks, volume);
            if (device == null || QUIET_UNTIL.getOrDefault(device.id(), 0L) > now) continue;
            QUIET_UNTIL.put(device.id(), now + REST + device.level().getRandom().nextInt(LONGEST_REST - REST + 1));
            Sounds.play(device.level(), device.pos(), Sounds.DRIVE_SEEK);
        }
    }

    static void forget() { QUIET_UNTIL.clear(); }

    /** The loaded machine whose hard drives hold this drive or array, or null. */
    private static @Nullable NetDevice spinning(Networks networks, UUID volume) {
        Vault vault = networks.storage().vault();
        Drive drive = vault.drive(volume);
        if (drive != null) return drive.spec().wear() == Wear.HOURS ? machine(networks, drive.host()) : null;
        RaidArray array = vault.array(volume);
        if (array == null) return null;
        for (int i = 0; i < array.slots(); i++) {
            UUID member = array.driveAt(i);
            Drive d = member == null ? null : vault.drive(member);
            if (d != null && d.spec().wear() == Wear.HOURS) return machine(networks, array.host());
        }
        return null;
    }

    private static @Nullable NetDevice machine(Networks networks, @Nullable UUID host) {
        return host == null ? null : networks.device(host.getLeastSignificantBits());
    }
}
