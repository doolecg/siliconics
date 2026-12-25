package dev.siliconics.neoforge.compat;

import com.enderio.enderio.content.paint.block.entity.PaintedBlockEntity;
import com.enderio.enderio.init.EIODataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class EnderIOCover {
    private EnderIOCover() {}

    public static void apply(BlockEntity entity, ItemStack stack) {
        var paint = stack.get(EIODataComponents.BLOCK_PAINT);
        if (entity instanceof PaintedBlockEntity painted && paint != null) painted.setPrimaryPaint(paint.paint());
    }
}
