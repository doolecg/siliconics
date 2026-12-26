package dev.siliconics.terminal;

import dev.siliconics.core.storage.RaidArray;
import dev.siliconics.core.storage.Store;
import dev.siliconics.network.Mount;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Network;
import dev.siliconics.network.Storage;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.jspecify.annotations.Nullable;

/** The figures behind the four lights of the title bar. */
public record TerminalStatus(boolean on, long usedKb, long capacityKb, double ramNeedMb, double ramMb, double speed, int devices, Raid raid, int arrays) {
    public enum Raid { NONE, HEALTHY, DEGRADED, OFFLINE }

    public static final TerminalStatus OFF = new TerminalStatus(false, 0, 0, 0, 0, 0, 0, Raid.NONE, 0);

    /** The figures of a network as last worked out. It goes when the network is built again. */
    private static final class Seen {
        long at = Long.MIN_VALUE;
        TerminalStatus status = OFF;
    }

    /** Looks at every store and device, so it is done once a tick however many screens ask. Drive faults and arrays change without any signal to cache on. */
    public static TerminalStatus of(@Nullable Network n) {
        if (n == null) return OFF;
        Seen seen = n.memo(Seen.class, x -> new Seen());
        if (n.now() != seen.at) {
            seen.at = n.now();
            seen.status = count(n);
        }
        return seen.status;
    }

    private static TerminalStatus count(Network n) {
        Map<Store, Boolean> counted = new IdentityHashMap<>();
        long used = 0, capacity = 0;
        Raid raid = Raid.NONE;
        int arrays = 0;
        for (Mount m : n.mounts()) {
            Store store = m.store();
            // A block with a store card does not say how much room it has, so only drives count here.
            if (!m.self() || counted.put(store, true) != null) continue;
            used += store.usedKb();
            capacity += store.capacityKb();
        }
        // A mount is only a view of what a machine holds, so the arrays are looked up by machine.
        for (NetDevice d : n.devices()) for (RaidArray a : d.networks().storage().vault().arrays(Storage.host(d))) {
            arrays++;
            Raid now = switch (a.state()) {
                case HEALTHY -> Raid.HEALTHY;
                case DEGRADED, REBUILDING -> Raid.DEGRADED;
                case OFFLINE -> Raid.OFFLINE;
            };
            if (now.compareTo(raid) > 0) raid = now;
        }
        return new TerminalStatus(true, used, capacity, Math.ceil(n.demand().ramMb()), n.ramMb(), Math.floor(n.speed() * 100) / 100, n.devices().size(), raid, arrays);
    }

    void write(RegistryFriendlyByteBuf buf) {
        buf.writeBoolean(on);
        buf.writeVarLong(usedKb);
        buf.writeVarLong(capacityKb);
        buf.writeDouble(ramNeedMb);
        buf.writeDouble(ramMb);
        buf.writeDouble(speed);
        buf.writeVarInt(devices);
        buf.writeEnum(raid);
        buf.writeVarInt(arrays);
    }

    static TerminalStatus read(RegistryFriendlyByteBuf buf) {
        return new TerminalStatus(buf.readBoolean(), buf.readVarLong(), buf.readVarLong(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                buf.readVarInt(), buf.readEnum(Raid.class), buf.readVarInt());
    }
}
