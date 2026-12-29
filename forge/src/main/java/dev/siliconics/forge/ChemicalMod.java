package dev.siliconics.forge;

import dev.siliconics.core.ResAmount;
import dev.siliconics.platform.Chemicals;
import java.util.function.Supplier;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import org.jspecify.annotations.Nullable;

/** A mod that has chemicals. The class behind this is only loaded when that mod is there. */
public interface ChemicalMod extends Chemicals {
    /** A lasting view of the chemicals on one side of a block. It gives the same store until that block changes. */
    Supplier<@Nullable ChemicalStore> beside(WorldServer level, BlockPos pos, EnumFacing side);
    /** What a recipe viewer shows, if it is a chemical. The amount is that of the thing itself. */
    @Nullable ResAmount shown(Object ingredient);
}
