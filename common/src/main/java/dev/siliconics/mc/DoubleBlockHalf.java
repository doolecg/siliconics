package dev.siliconics.mc;

import net.minecraft.util.IStringSerializable;

public enum DoubleBlockHalf implements IStringSerializable {
    UPPER, LOWER;
    @Override public String getName() { return this == UPPER ? "upper" : "lower"; }
    @Override public String toString() { return getName(); }
}
