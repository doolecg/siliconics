package dev.siliconics.mc;

import net.minecraft.nbt.NBTTagCompound;

/** A {@link ValueOutput} over a new tag, which {@link #buildResult()} hands back. */
public final class TagValueOutput extends ValueOutput {
    private TagValueOutput(NBTTagCompound tag, HolderLookup.Provider registries) { super(tag, registries); }

    public static TagValueOutput createWithContext(ProblemReporter reporter, HolderLookup.Provider registries) { return new TagValueOutput(new NBTTagCompound(), registries); }

    public NBTTagCompound buildResult() { return tag(); }
}
