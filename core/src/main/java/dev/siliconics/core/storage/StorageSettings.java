package dev.siliconics.core.storage;

import java.util.Objects;

/**
 * The server config figures for storage.
 *
 * @param salvageFraction share of each destroyed type the recovery bench can give back, 0 to 1
 * @param wornBelow health under which a drive shows as worn, 0 to 1
 * @param enduranceSpread how far one drive's endurance may differ from its rating, 0.1 being 10% either
 *     way; without it identical drives in an array would all fail on the same write
 * @param rebuildStress extra wear on each surviving RAID 5 member, per item or tick of rebuild, 0 for none
 */
public record StorageSettings(FailureMode mode, double salvageFraction, double wornBelow,
                              double enduranceSpread, double rebuildStress) {
    public static final StorageSettings DEFAULTS = new StorageSettings(FailureMode.RECOVERABLE, 0.5, 0.25, 0.1, 1);

    public StorageSettings {
        Objects.requireNonNull(mode);
        if (!(salvageFraction >= 0 && salvageFraction <= 1)) {
            throw new IllegalArgumentException("Salvage fraction " + salvageFraction);
        }
        if (!(enduranceSpread >= 0 && enduranceSpread < 1)) {
            throw new IllegalArgumentException("Endurance spread " + enduranceSpread);
        }
        if (!(rebuildStress >= 0)) throw new IllegalArgumentException("Rebuild stress " + rebuildStress);
    }
}
