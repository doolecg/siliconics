package dev.siliconics.computer;

import dev.siliconics.core.sim.PartSpec;
import dev.siliconics.core.sim.PartType;
import dev.siliconics.core.storage.Drive;
import dev.siliconics.core.storage.Vault;
import dev.siliconics.mc.Levels;
import dev.siliconics.mc.Stacks;
import dev.siliconics.network.NetDevice;
import dev.siliconics.network.Storage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Keeps the drives a machine holds as items in step with the drives it has mounted in the world's storage. */
public final class DriveBay {
    private final NetDevice device;
    private Set<UUID> fitted = new HashSet<>();

    public DriveBay(NetDevice device) { this.device = device; }

    private Vault vault() { return device.networks().storage().vault(); }

    /**
     * Call after the drives in the machine changed, and when the device joins a network. Gives each new drive its id.
     * A second copy of a drive, such as one made in creative mode, is left out.
     */
    public void refresh(List<ItemStack> drives) {
        Vault vault = vault();
        UUID host = Storage.host(device);
        Set<UUID> now = new HashSet<>();
        for (ItemStack stack : drives) {
            PartSpec spec = Part.of(Levels.registryAccess(device.level()), stack);
            // The slots refuse an OS drive, but something else may set one without asking.
            if (spec == null || spec.type() != PartType.DRIVE || OsLabel.on(stack)) continue;
            UUID id = DriveItem.id(stack);
            if (id == null) id = UUID.randomUUID();
            Drive d = vault.create(id, Part.drive(spec));
            if (!now.contains(id) && vault.mount(host, id)) now.add(id);
            label(stack, id, d);
        }
        for (UUID gone : fitted) if (!now.contains(gone)) vault.unmount(host, gone);
        fitted = now;
        device.networks().storage().setDirty();
        device.changed();
    }

    /** Brings the tooltips of the drives up to date. */
    public void label(List<ItemStack> drives) {
        for (ItemStack stack : drives) {
            UUID id = DriveItem.id(stack);
            Drive d = id == null ? null : vault().drive(id);
            if (d != null) label(stack, id, d);
        }
    }

    private void label(ItemStack stack, UUID id, Drive d) {
        DriveItem.Label l = DriveItem.Label.of(vault(), Levels.registryAccess(device.level()), id, d);
        if (!l.equals(Stacks.get(stack, Hardware.DRIVE_LABEL.get()))) Stacks.set(stack, Hardware.DRIVE_LABEL.get(), l);
    }

    /** The machine is gone. Its drives can be fitted elsewhere. Call before the device is removed from the network. */
    public void release(List<ItemStack> drives) {
        label(drives);
        vault().unmountAll(Storage.host(device));
        fitted = new HashSet<>();
        device.networks().storage().setDirty();
    }

    /** The drive an item stands for, or null if it is not one that this machine has mounted. */
    public @Nullable Drive drive(ItemStack stack) {
        UUID id = DriveItem.id(stack);
        return id != null && fitted.contains(id) ? vault().drive(id) : null;
    }
    public List<Drive> drives() {
        List<Drive> out = new ArrayList<>();
        for (UUID id : fitted) { Drive d = vault().drive(id); if (d != null) out.add(d); }
        return out;
    }
}
