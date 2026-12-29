package dev.siliconics.mc;

import com.mojang.serialization.Codec;
import java.util.Locale;
import net.minecraft.util.IStringSerializable;

/** Which page of the recipe book. 1.12.2 finds that out by itself. */
public enum CraftingBookCategory implements IStringSerializable {
    BUILDING, REDSTONE, EQUIPMENT, MISC;
    public static final Codec<CraftingBookCategory> CODEC = GameCodecs.fromEnum(CraftingBookCategory::values);
    @Override public String getName() { return name().toLowerCase(Locale.ROOT); }
}
