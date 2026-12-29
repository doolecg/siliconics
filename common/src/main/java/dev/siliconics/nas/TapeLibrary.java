package dev.siliconics.nas;

import dev.siliconics.core.net.Role;
import dev.siliconics.mc.Stacks;
import dev.siliconics.network.NetDevice;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.inventory.IInventory;
import net.minecraft.tileentity.TileEntity;

/** The network side of a tape library. Backups belong to the tapes, so they leave with them. */
public class TapeLibrary extends NetDevice implements BackupTarget {
    private final IInventory tapes;
    private final Runnable look;
    private boolean running;

    public TapeLibrary(TileEntity host, int slot, IInventory tapes, Runnable look) {
        super(host, slot);
        this.tapes = tapes;
        this.look = look;
    }

    static long tapeKb() { return (long) (NasFeature.TAPE_TB.get() * 1_000_000_000); }

    @Override public Map<UUID, Long> room() {
        if (!on()) return Map.of();
        Backups store = Backups.of(level().getMinecraftServer());
        Map<UUID, Long> out = new LinkedHashMap<>();
        for (int i = 0; i < tapes.getSizeInventory(); i++) {
            UUID id = Stacks.get(tapes.getStackInSlot(i), NasFeature.TAPE_ID.get());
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
        if (now == running) return;
        running = now;
        look.run();
        changed();
    }
}
