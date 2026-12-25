package dev.siliconics.neoforge;

import dev.siliconics.core.ResAmount;
import dev.siliconics.platform.Chemicals;
import dev.siliconics.platform.Faces;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import org.jspecify.annotations.Nullable;

/** A mod that has chemicals. The class behind this is only loaded when that mod is there. */
public interface ChemicalMod extends Chemicals {
    /** Offers our blocks to its tubes and machines, as {@link NeoForgeFaces} does to pipes. */
    void register(RegisterCapabilitiesEvent event);
    /** A lasting view of the chemicals on one side of a block. It gives the same store until that block changes. */
    Supplier<@Nullable ChemicalStore> beside(ServerLevel level, BlockPos pos, Direction side);
    /** What a recipe viewer shows, if it is a chemical. The amount is that of the thing itself. */
    @Nullable ResAmount shown(Object ingredient);
}
