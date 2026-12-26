package dev.siliconics.mc;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** Makes a {@link ValueInput} over a tag. */
public final class TagValueInput {
    private TagValueInput() {}

    public static ValueInput create(ProblemReporter reporter, HolderLookup.Provider registries, CompoundTag tag) { return ValueInput.of(tag, registries); }
}
