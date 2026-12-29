package dev.siliconics.mc;

import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;

public final class Heightmap {
    private Heightmap() {}
    public enum Types {
        OCEAN_FLOOR, MOTION_BLOCKING_NO_LEAVES;
        boolean stops(IBlockState s) {
            Material m = s.getMaterial();
            return this == OCEAN_FLOOR ? m.blocksMovement() : (m.blocksMovement() || m.isLiquid()) && m != Material.LEAVES;
        }
    }
}
