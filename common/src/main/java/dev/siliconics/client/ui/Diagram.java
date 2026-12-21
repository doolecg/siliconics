package dev.siliconics.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

/**
 * A drawing of a machine at work. The sheet holds it twice, as {@code name_empty} and {@code name_full}, and each part of the lit
 * one is uncovered while the progress runs from its start to its end.
 */
public record Diagram(String name, Part... parts) {
    public enum Way { RIGHT, DOWN, UP }
    /** A rectangle of the picture. One whose start and end are equal is lit whenever there is any progress. */
    public record Part(int x, int y, int w, int h, Way way, double from, double to) {}

    public void draw(GuiGraphicsExtractor g, int x, int y, double progress) {
        Theme.draw(g, name + "_empty", x, y);
        if (progress <= 0) return;
        for (Part p : parts) {
            double share = p.to <= p.from ? 1 : Math.clamp((progress - p.from) / (p.to - p.from), 0, 1);
            int w = p.way == Way.RIGHT ? (int) Math.round(p.w * share) : p.w, h = p.way == Way.RIGHT ? p.h : (int) Math.round(p.h * share);
            if (w <= 0 || h <= 0) continue;
            int left = x + p.x, top = y + p.y + (p.way == Way.UP ? p.h - h : 0);
            g.enableScissor(left, top, left + w, top + h);
            Theme.draw(g, name + "_full", x, y);
            g.disableScissor();
        }
    }

    private static final int BLADES = 6;
    /** Draws the generator's turbine over its lit picture. It moves on by one step every tick. */
    public static void rotor(GuiGraphicsExtractor g, int x, int y, int ticks) { Theme.draw(g, "rotor_" + Math.floorMod(ticks, BLADES), x + 53, y + 24); }

    /** A pipe with a fluid in it as the game itself draws it, up to {@code share} of its height. */
    public static void fluid(GuiGraphicsExtractor g, int x, int y, double share, @Nullable Fluid fluid) {
        Theme.draw(g, "water_tank_empty", x, y);
        int high = share <= 0 || fluid == null ? 0 : Math.clamp(Math.round(48 * share), 1, 48), foot = y + 51;
        if (high > 0) {
            g.enableScissor(x + 1, foot - high, x + 11, foot);
            for (int top = foot - 16; top > foot - high - 16; top -= 16) g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite(fluid), x + 1, top, 16, 16, colour(fluid, null, null));
            g.disableScissor();
        }
        Theme.draw(g, "water_tank_full", x, y);
    }
    public static void water(GuiGraphicsExtractor g, int x, int y, double share) { fluid(g, x, y, share, Fluids.WATER); }

    /** The blue that plains and forests give their water. */
    private static final int WATER = 0xFF3F76E4;
    private static FluidModel model(Fluid fluid) { return Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(fluid.defaultFluidState()); }
    public static TextureAtlasSprite sprite(Fluid fluid) { return model(fluid).stillMaterial().sprite(); }
    /** The colour a fluid is drawn in, at a place in a world or in general. */
    public static int colour(Fluid fluid, @Nullable BlockAndTintGetter level, @Nullable BlockPos at) {
        var tint = model(fluid).tintSource();
        if (tint == null) return 0xFFFFFFFF;
        if (level == null && fluid == Fluids.WATER) return WATER;
        BlockState block = fluid.defaultFluidState().createLegacyBlock();
        return 0xFF000000 | (level == null ? tint.color(block) : tint.colorInWorld(block, level, at));
    }

    /** A tall store of energy that fills from the bottom. */
    public static final Diagram TANK = new Diagram("tank", new Part(0, 0, 12, 54, Way.UP, 0, 1));
    /** Wafer and material run in, light falls through the mask on to the wafer, and the chip runs out. */
    public static final Diagram LITHOGRAPHY = new Diagram("litho", new Part(0, 0, 31, 54, Way.RIGHT, 0, 0.25), new Part(31, 18, 31, 36, Way.DOWN, 0.25, 0.75), new Part(62, 0, 41, 54, Way.RIGHT, 0.75, 1));
    /** The boiler and turbine run while there is fire. Steam and then current pass along the lines, again and again. */
    public static final Diagram GENERATOR = new Diagram("generator", new Part(0, 0, 31, 17, Way.RIGHT, 0, 0), new Part(49, 20, 27, 28, Way.RIGHT, 0, 0),
            new Part(31, 0, 34, 20, Way.RIGHT, 0, 0.5), new Part(76, 20, 45, 28, Way.RIGHT, 0.5, 1));
    /** The broken part and the materials run in, the bench works on them, and the mended part runs out. */
    public static final Diagram BENCH = new Diagram("bench", new Part(0, 0, 33, 31, Way.RIGHT, 0, 0.3), new Part(62, 21, 10, 10, Way.UP, 0, 0.3), new Part(33, 0, 29, 31, Way.DOWN, 0.3, 0.7), new Part(62, 0, 46, 21, Way.RIGHT, 0.7, 1));
    public static final Diagram CONDENSER = new Diagram("condenser", new Part(0, 0, 34, 34, Way.RIGHT, 0, 0.3), new Part(34, 0, 23, 34, Way.DOWN, 0.6, 0.8), new Part(57, 0, 34, 34, Way.RIGHT, 0.8, 1));
    public static final Diagram SCANNER = new Diagram("scanner", new Part(0, 0, 17, 34, Way.RIGHT, 0, 0.15), new Part(17, 0, 38, 34, Way.DOWN, 0.15, 0.85), new Part(55, 0, 17, 34, Way.RIGHT, 0.85, 1));
    public static final Diagram REPLICATOR = new Diagram("replicator", new Part(0, 0, 18, 34, Way.RIGHT, 0, 0.15), new Part(18, 0, 36, 34, Way.UP, 0.15, 0.85), new Part(54, 0, 18, 34, Way.RIGHT, 0.85, 1));
    public static final Diagram COOLANT = new Diagram("coil", new Part(0, 0, 160, 12, Way.RIGHT, 0, 1));
}
