package dev.siliconics.core.clean;

import java.util.Locale;

public enum Reason {
    NO_CONTROLLER, MISSING_SHELL, MISSING_FILTER, OPEN_DOOR, EXTRA_CONTROLLER, DIRTY_BLOCK, NOT_ALLOWED;

    /** Whether the fault lets outside air in, which drains cleanliness rather than only stopping its rise. */
    public boolean breaksSeal() {
        return this == NO_CONTROLLER || this == MISSING_SHELL || this == MISSING_FILTER || this == OPEN_DOOR;
    }

    /** Translation key. */
    public String key() { return "siliconics.cleanroom.fault." + name().toLowerCase(Locale.ROOT); }
}
