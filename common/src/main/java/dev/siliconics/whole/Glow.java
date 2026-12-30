package dev.siliconics.whole;

import dev.siliconics.block.MachineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** How the lamps of a large model burn. In the block state {@code lit} says that it runs, and {@code warn} that something is wrong. */
public enum Glow {
    OFF(false, false), ON(true, false), /** It cannot run. */ FAULT(false, true), /** It still runs. */ LOW(true, true);

    public static final BooleanProperty WARN = BooleanProperty.create("warn");

    public final boolean runs, warns;
    Glow(boolean runs, boolean warns) { this.runs = runs; this.warns = warns; }

    public static Glow of(BlockState s) { return s.getValue(WARN) ? s.getValue(MachineBlock.LIT) ? LOW : FAULT : s.getValue(MachineBlock.LIT) ? ON : OFF; }
    public BlockState on(BlockState s) { return s.setValue(MachineBlock.LIT, runs).setValue(WARN, warns); }
}
