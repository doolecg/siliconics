package dev.siliconics.nas;

import dev.siliconics.core.net.Role;
import dev.siliconics.network.NetDevice;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The network side of a tape library. Backups belong to the tapes, so they leave with them. */
public class TapeLibrary extends NetDevice implements BackupTarget {
    private final Container tapes;
    private final Runnable look;
    private boolean running;
    /** Whether the block has shown how this is since it loaded. It may have been saved while it ran, and have no power now. */
    private boolean looked;

    public TapeLibrary(BlockEntity host, int slot, Container tapes, Runnable look) {
        super(host, slot);
        this.tapes = tapes;
        this.look = look;
    }

    static long tapeKb() { return (long) (NasFeature.TAPE_TB.get() * 1_000_000_000); }

    @Override public Map<UUID, Long> room() {
        if (!on()) return Map.of();
        Backups store = Backups.of(level().getServer());
        Map<UUID, Long> out = new LinkedHashMap<>();
        for (int i = 0; i < tapes.getContainerSize(); i++) {
            UUID id = tapes.getItem(i).get(NasFeature.TAPE_ID.get());
            if (id != null) out.put(id, Math.max(0, tapeKb() - store.sizeKb(id)));
        }
        return out;
    }
    @Override public boolean slow() { return true; }

    @Override public String kind() { return "siliconics.device.tape_library"; }
    @Override public Role role() { return Role.END; }
    @Override public int powerPorts() { return POWER_SOCKETS; }
    @Override public boolean on() { return running; }
    @Override public double wants() { return NasFeature.TAPE_WATTS.get(); }
    @Override public void powered(double watts) {
        boolean now = holds(watts, running);
        if (now == running && looked) return;
        boolean other = now != running;
        running = now;
        looked = true;
        look.run();
        if (other) changed();
    }
}
