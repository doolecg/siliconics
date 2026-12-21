package dev.siliconics.pocket;

import java.util.Locale;
import net.minecraft.util.StringRepresentable;

/** What a world port does beside joining its cables to the computer. */
public enum PortMode implements StringRepresentable {
    CABLES, INPUT, OUTPUT;

    @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
}
