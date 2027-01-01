package dev.siliconics.client.ui;

import dev.siliconics.Keys;
import dev.siliconics.core.ResKey;
import java.util.function.ToIntBiFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/** A fluid where a window would draw an item: its still picture, tinted, which the atlas animates. */
public final class FluidPicture {
    private FluidPicture() {}

    /** The colour of a fluid with what it carries. A loader that tints by that data, as for potions of other mods, sets this. */
    public static ToIntBiFunction<Fluid, DataComponentPatch> tint = (fluid, patch) -> Diagram.colour(fluid, null, null);

    /** Draws the fluid of this key over 16 by 16 pixels. Nothing if the game has no such fluid. */
    public static void draw(GuiGraphicsExtractor g, ResKey key, int x, int y) {
        Fluid fluid = Keys.fluid(key);
        if (fluid != null) g.blitSprite(RenderPipelines.GUI_TEXTURED, Diagram.sprite(fluid), x, y, 16, 16, colour(key, fluid));
    }

    /** The colour this key is drawn in. */
    public static int colour(ResKey key, Fluid fluid) {
        var level = Minecraft.getInstance().level;
        // A message in the corner can outlast the world whose registries read the data.
        DataComponentPatch patch = key.hasData() && level != null ? Keys.in(level.registryAccess()).patch(key) : DataComponentPatch.EMPTY;
        return tint.applyAsInt(fluid, patch == null ? DataComponentPatch.EMPTY : patch);
    }

    /** Draws the fluid a marked stack stands for. False for any other stack, which the caller then draws as an item. */
    public static boolean marked(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        ResKey fluid = Keys.marked(stack);
        if (fluid != null) draw(g, fluid, x, y);
        return fluid != null;
    }

    /** A stack as a window shows it. */
    public static void item(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        if (!marked(g, stack, x, y)) g.item(stack, x, y);
    }
}
