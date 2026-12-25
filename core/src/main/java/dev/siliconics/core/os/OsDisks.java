package dev.siliconics.core.os;

import dev.siliconics.core.comms.Address;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongPredicate;
import java.util.function.LongSupplier;

/** Every OS disk of a world, and which device each of them is fitted in. */
public final class OsDisks {
    private final Map<UUID, OsDisk> disks = new LinkedHashMap<>();
    private final Map<Long, OsDisk> fitted = new HashMap<>(), numbered = new HashMap<>();

    /**
     * The disk with this id, or a blank one.
     *
     * @param number asked for the number of a new disk
     */
    public OsDisk create(UUID id, LongSupplier number) {
        OsDisk known = disks.get(id);
        if (known != null) return known;
        OsDisk made = new OsDisk(id, number.getAsLong(), 0, List.of());
        put(made);
        return made;
    }

    /** The disk with this id, or null. */
    public OsDisk disk(UUID id) { return disks.get(id); }
    /** The disk fitted in a device, or null. */
    public OsDisk at(long host) { return fitted.get(host); }
    /** The disk with this address, or null. */
    public OsDisk at(String address) {
        long number = Address.number(address);
        return number < 0 ? null : numbered.get(number);
    }
    public Collection<OsDisk> all() { return Collections.unmodifiableCollection(disks.values()); }

    /**
     * Fits a disk in a device and takes out the one that was there. A copy of a disk is refused.
     *
     * @param holds whether the device it was last fitted in still holds it. It may not, if the game stopped between two saves.
     */
    public boolean mount(long host, UUID id, LongPredicate holds) {
        OsDisk disk = disks.get(id);
        if (disk == null) return false;
        if (disk.host == host) return true;
        if (disk.host != 0 && holds.test(disk.host)) return false;
        unmount(disk.host);
        unmount(host);
        disk.host = host;
        fitted.put(host, disk);
        return true;
    }

    public void unmount(long host) {
        OsDisk disk = fitted.remove(host);
        if (disk != null) disk.host = 0;
    }

    public void remove(UUID id) {
        OsDisk disk = disks.remove(id);
        if (disk == null) return;
        fitted.remove(disk.host, disk);
        numbered.remove(Address.number(address(disk.number())), disk);
    }

    /** Adds a disk that was saved. */
    public void put(OsDisk saved) {
        disks.put(saved.id(), saved);
        numbered.put(Address.number(address(saved.number())), saved);
        if (saved.host != 0) fitted.put(saved.host, saved);
    }

    /** The address people and scripts use. */
    public static String address(long number) { return Address.text(number); }
}
