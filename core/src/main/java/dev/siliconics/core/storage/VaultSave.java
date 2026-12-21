package dev.siliconics.core.storage;

import dev.siliconics.core.ResKey;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The plain form of a {@link Vault}. Null fields mean "none". */
public record VaultSave(List<DriveSave> drives, List<ArraySave> arrays, List<WreckSave> wrecks) {
    /** {@code wear} is KB written for drives that wear by writes, ticks powered for those that wear by hours. */
    public record DriveSave(UUID id, DriveSpec spec, long wear, boolean failed, boolean cold, Drive.Membership member,
                            UUID host, UUID lastHost, UUID spareFor, UUID wreck, Map<ResKey, Long> contents) {}

    public record ArraySave(UUID id, RaidLevel level, long generation, List<SlotSave> slots, List<UUID> spares,
                            UUID host, UUID lastHost, Map<ResKey, Long> contents) {}

    /** {@code left} is the items still to be rebuilt. */
    public record SlotSave(UUID drive, long generation, long left) {}

    /** {@code owed} is null until the recovery bench has made its offer. */
    public record WreckSave(UUID id, UUID volume, UUID host, Map<ResKey, Long> owed, Map<ResKey, Long> contents) {}
}
