package dev.siliconics.mc;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraftforge.fluids.BlockFluidBase;
import net.minecraftforge.fluids.IFluidBlock;

/** The fluid in one block of the world. */
public record FluidState(Fluid type, boolean source, IBlockState block) {
    static FluidState of(IBlockState s) {
        Block b = s.getBlock();
        if (b instanceof BlockLiquid) return new FluidState(s.getMaterial() == Material.LAVA ? Fluids.LAVA : Fluids.WATER, s.getValue(BlockLiquid.LEVEL) == 0, s);
        if (b instanceof IFluidBlock f && f.getFluid() != null) return new FluidState(Fluid.of(f.getFluid()), !(b instanceof BlockFluidBase) || s.getValue(BlockFluidBase.LEVEL) == 0, s);
        return Fluids.EMPTY.defaultFluidState();
    }
    public Fluid getType() { return type; }
    public boolean isSource() { return source; }
    public boolean isEmpty() { return type == Fluids.EMPTY; }
    public boolean is(TagKey<Fluid> tag) { return tag == FluidTags.WATER ? type == Fluids.WATER : tag == FluidTags.LAVA ? type == Fluids.LAVA : type.builtInRegistryHolder().is(tag); }
    public IBlockState createLegacyBlock() { return block; }
}
