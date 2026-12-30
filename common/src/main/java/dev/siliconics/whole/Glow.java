package dev.siliconics.whole;

import dev.siliconics.block.MachineBlock;
import net.minecraft.block.properties.PropertyBool;
import net.minecraft.block.state.IBlockState;

/** How the lamps of a large model burn. In the block state {@code lit} says that it runs, and {@code warn} that something is wrong. */
public enum Glow {
    OFF(false, false), ON(true, false), /** It cannot run. */ FAULT(false, true), /** It still runs. */ LOW(true, true);

    public static final PropertyBool WARN = PropertyBool.create("warn");

    public final boolean runs, warns;
    Glow(boolean runs, boolean warns) { this.runs = runs; this.warns = warns; }

    public static Glow of(IBlockState s) { return s.getValue(WARN) ? s.getValue(MachineBlock.LIT) ? LOW : FAULT : s.getValue(MachineBlock.LIT) ? ON : OFF; }
    public IBlockState on(IBlockState s) { return s.withProperty(MachineBlock.LIT, runs).withProperty(WARN, warns); }
}
