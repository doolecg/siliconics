package dev.siliconics.mc;

import net.minecraftforge.common.crafting.IShapedRecipe;

public final class ShapedRecipe extends GameRecipe {
    private final int width;
    ShapedRecipe(IShapedRecipe of) { super(of); width = of.getRecipeWidth(); }
    public int getWidth() { return width; }
}
