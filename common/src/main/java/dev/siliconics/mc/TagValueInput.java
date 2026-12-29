package dev.siliconics.mc;

import net.minecraft.nbt.NBTTagCompound;

/** Makes a {@link ValueInput} over a tag. */
public final class TagValueInput {
    private TagValueInput() {}

    public static ValueInput create(ProblemReporter reporter, HolderLookup.Provider registries, NBTTagCompound tag) { return ValueInput.of(tag, registries); }
}
