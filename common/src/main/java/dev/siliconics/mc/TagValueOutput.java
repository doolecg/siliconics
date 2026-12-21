package dev.siliconics.mc;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** A {@link ValueOutput} over a new tag, which {@link #buildResult()} hands back. */
public final class TagValueOutput extends ValueOutput {
    private TagValueOutput(CompoundTag tag, HolderLookup.Provider registries) { super(tag, registries); }

    public static TagValueOutput createWithContext(ProblemReporter reporter, HolderLookup.Provider registries) { return new TagValueOutput(new CompoundTag(), registries); }

    public CompoundTag buildResult() { return tag(); }
}
