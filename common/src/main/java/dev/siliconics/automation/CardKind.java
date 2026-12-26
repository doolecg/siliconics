package dev.siliconics.automation;

import java.util.List;
import java.util.Locale;

/** The six cards and the modes each of them understands. */
public enum CardKind {
    ITEM(Mode.IMPORT, Mode.EXPORT, Mode.STOCK, Mode.STORE, Mode.SENSE, Mode.ACCESS),
    FLUID(Mode.IMPORT, Mode.EXPORT, Mode.STOCK, Mode.STORE, Mode.SENSE, Mode.ACCESS),
    POWER(Mode.IMPORT, Mode.EXPORT, Mode.STOCK, Mode.SENSE),
    REDSTONE(Mode.IMPORT, Mode.EXPORT),
    MACHINE(),
    WORLD(Mode.IMPORT, Mode.EXPORT, Mode.USE, Mode.SENSE);

    private final List<Mode> modes;

    CardKind(Mode... modes) { this.modes = List.of(modes); }

    public List<Mode> modes() { return modes; }
    /** The translation key of a mode as this card calls it. */
    public String modeKey(Mode mode) {
        String name = switch (this) {
            case REDSTONE -> mode == Mode.IMPORT ? "send" : "receive";
            case WORLD -> mode == Mode.IMPORT ? "break" : mode == Mode.EXPORT ? "place" : mode.name().toLowerCase(Locale.ROOT);
            default -> mode.name().toLowerCase(Locale.ROOT);
        };
        return "siliconics.mode." + name;
    }
    /** Whether the card chooses what it moves with samples. */
    public boolean filtered() { return this == ITEM || this == FLUID || this == WORLD; }
}
