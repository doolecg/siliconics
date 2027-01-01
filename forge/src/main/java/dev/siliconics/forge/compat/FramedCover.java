package dev.siliconics.forge.compat;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import xfacthd.framedblocks.api.block.FramedBlockEntity;
import xfacthd.framedblocks.api.block.FramedProperties;

/** A framed block keeps in its state whether what it is dressed in is solid, and changes that only once it stands in the world. */
public final class FramedCover {
    private FramedCover() {}

    public static BlockState dressed(Level level, BlockEntity entity) {
        BlockState state = entity.getBlockState();
        return entity instanceof FramedBlockEntity framed && state.hasProperty(FramedProperties.SOLID)
                ? state.setValue(FramedProperties.SOLID, framed.getCamo().isSolid(level, entity.getBlockPos())) : state;
    }
}
