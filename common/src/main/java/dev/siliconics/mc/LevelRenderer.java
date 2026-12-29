package dev.siliconics.mc;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

public final class LevelRenderer {
    private LevelRenderer() {}
    public static int getLightColor(World level, BlockPos pos) { return level.getCombinedLight(pos, 0); }
}
