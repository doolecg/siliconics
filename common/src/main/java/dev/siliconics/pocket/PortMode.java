package dev.siliconics.pocket;

import java.util.Locale;
import net.minecraft.util.IStringSerializable;

/** What a world port does beside joining its cables to the computer. */
public enum PortMode implements IStringSerializable {
    CABLES, INPUT, OUTPUT;

    @Override public String getName() { return name().toLowerCase(Locale.ROOT); }
}
