package dev.siliconics.client.ui;

import dev.siliconics.core.Maths;
import dev.siliconics.Keys;
import dev.siliconics.client.ClientReg;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.GuiPipeline;
import dev.siliconics.platform.Platform;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

/**
 * A drawing of a machine at work. The sheet holds it twice, as {@code name_empty} and {@code name_full}, and each part of the lit
 * one is uncovered while the progress runs from its start to its end. What moves by itself is drawn over that.
 */
public record Diagram(String name, Moving moving, Part... parts) {
    public enum Way { RIGHT, DOWN, UP }
    /** A rectangle of the picture. One whose start and end are equal is lit as a whole from there on. */
    public record Part(int x, int y, int w, int h, Way way, double from, double to) {
        double share(double progress) { return to <= from ? progress >= from ? 1 : 0 : Maths.clamp((progress - from) / (to - from), 0, 1); }
    }
    /** Draws what moves in a machine that works. {@code ticks} is the time in twentieths of a second. */
    private interface Moving { void draw(GuiGraphicsExtractor g, int x, int y, double progress, int ticks); }

    public void draw(GuiGraphicsExtractor g, int x, int y, double progress) {
        Theme.draw(g, name + "_empty", x, y);
        if (progress > 0) for (Part p : parts) {
            double share = p.share(progress);
            int w = p.way == Way.RIGHT ? (int) Math.round(p.w * share) : p.w, h = p.way == Way.RIGHT ? p.h : (int) Math.round(p.h * share);
            if (w <= 0 || h <= 0) continue;
            int left = x + p.x, top = y + p.y + (p.way == Way.UP ? p.h - h : 0);
            g.enableScissor(left, top, left + w, top + h);
            Theme.draw(g, name + "_full", x, y);
            g.disableScissor();
        }
        moving.draw(g, x, y, progress, (int) (Util.getMillis() / 50 % 1_000_000));
    }

    private static final int CURRENT = 0xFFF3DC8C, WHITE = 0xFFECEFF1, PALE = 0xFFD5C0F2, TEAL = 0xFF7CBCB6, BUBBLE = 0xFF8CC5F0, DASH = 6;
    private static final Moving STILL = (g, x, y, progress, ticks) -> {};

    /**
     * A bright dash in a channel. {@code path} names its corners, x and y in turn. The dash runs on and on through a channel that is lit
     * from end to end, and rides at the front of one that is still being filled.
     */
    private static void flow(GuiGraphicsExtractor g, int x, int y, int colour, double share, int ticks, int... path) {
        int length = 0;
        for (int i = 2; i < path.length; i += 2) length += Math.abs(path[i] - path[i - 2]) + Math.abs(path[i + 1] - path[i - 1]);
        if (share <= 0) return;
        int head = share < 1 ? (int) Math.round(length * share) : Math.floorMod(ticks, length + DASH), passed = 0;
        for (int i = 2; i < path.length; i += 2) {
            int dx = Integer.signum(path[i] - path[i - 2]), dy = Integer.signum(path[i + 1] - path[i - 1]), run = Math.abs(path[i] - path[i - 2]) + Math.abs(path[i + 1] - path[i - 1]);
            int from = Math.max(0, head - DASH - passed), to = Math.min(run, head - passed);
            if (to > from) {
                int ax = x + path[i - 2] + dx * from, ay = y + path[i - 1] + dy * from, bx = x + path[i - 2] + dx * (to - 1), by = y + path[i - 1] + dy * (to - 1);
                g.fill(Math.min(ax, bx), Math.min(ay, by), Math.max(ax, bx) + 1, Math.max(ay, by) + 1, colour);
            }
            passed += run;
        }
    }
    private static double share(double progress, double from, double to) { return Maths.clamp((progress - from) / (to - from), 0, 1); }

    private static final int FLAMES = 3;
    /** The fire under a boiler, {@code share} of it still to burn. */
    public static void flame(GuiGraphicsExtractor g, int x, int y, double share) {
        Theme.draw(g, "flame_empty", x, y);
        int w = Theme.width("flame_empty"), h = Theme.height("flame_empty"), high = (int) Math.ceil(share * h);
        if (high <= 0) return;
        g.enableScissor(x, y + h - high, x + w, y + h);
        Theme.draw(g, "flame_" + Util.getMillis() / 150 % FLAMES, x, y);
        g.disableScissor();
    }

    /** A pipe with a fluid in it as the game itself draws it, up to {@code share} of its height. */
    public static void fluid(GuiGraphicsExtractor g, int x, int y, double share, @Nullable Fluid fluid) { fluid(g, x, y, share, fluid == null ? null : ResKey.fluid(BuiltInRegistries.FLUID.getKey(fluid).toString())); }
    /** The same with a fluid or a chemical. What this game does not know leaves the pipe empty. */
    public static void fluid(GuiGraphicsExtractor g, int x, int y, double share, @Nullable ResKey held) {
        Theme.draw(g, "water_tank_empty", x, y);
        int high = share <= 0 || held == null || Keys.fluid(held) == null && !Keys.chemical(held) ? 0 : Maths.clamp(Math.round(48 * share), 1, 48), foot = y + 51;
        if (high > 0) {
            g.enableScissor(x + 1, foot - high, x + 11, foot);
            for (int top = foot - 16; top > foot - high - 16; top -= 16) g.blitSprite(GuiPipeline.TEXTURED, sprite(held), x + 1, top, 16, 16, colour(held, null, null));
            g.disableScissor();
        }
        Theme.draw(g, "water_tank_full", x, y);
    }
    public static void water(GuiGraphicsExtractor g, int x, int y, double share) { fluid(g, x, y, share, Fluids.WATER); }

    /** The picture of a fluid or chemical that this game knows. */
    public static TextureAtlasSprite sprite(ResKey held) {
        Fluid fluid = Keys.fluid(held);
        return fluid != null ? sprite(fluid) : Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(Platform.GET.chemicals().icon(held));
    }
    /** The colour it is drawn in. */
    public static int colour(ResKey held, @Nullable BlockAndTintGetter level, @Nullable BlockPos at) {
        Fluid fluid = Keys.fluid(held);
        return fluid != null ? colour(fluid, level, at) : 0xFF000000 | Platform.GET.chemicals().tint(held);
    }

    /** The blue that plains and forests give their water. */
    private static final int WATER = 0xFF3F76E4;
    public static TextureAtlasSprite sprite(Fluid fluid) { return ClientReg.fluids.still(fluid); }
    /** The colour a fluid is drawn in, at a place in a world or in general. */
    public static int colour(Fluid fluid, @Nullable BlockAndTintGetter level, @Nullable BlockPos at) {
        if (level == null && fluid == Fluids.WATER) return WATER;
        return 0xFF000000 | ClientReg.fluids.tint(fluid, level, at);
    }

    /** A tall store of energy that fills from the bottom. */
    public static final Diagram TANK = new Diagram("tank", STILL, new Part(0, 0, 12, 54, Way.UP, 0, 1));

    /** Wafer and material run in, light falls through the mask on to the wafer and burns in one column of chips after another, and the result runs out. */
    public static final Diagram LITHOGRAPHY = new Diagram("litho", (g, x, y, progress, ticks) -> {
        if (progress >= 0.25) {
            flow(g, x, y, CURRENT, 1, ticks, 0, 10, 12, 10, 12, 45, 31, 45);
            // The two run as one from where their channels meet.
            flow(g, x, y, CURRENT, 1, ticks - 35, 0, 45, 31, 45);
        }
        if (progress >= 0.25 && progress < 0.75) {
            int down = ticks / 2 % 15, half = 3 + down / 2;
            g.fill(x + 46 - half, y + 26 + down, x + 47 + half, y + 27 + down, WHITE);
        }
        flow(g, x, y, CURRENT, share(progress, 0.75, 1) * 0.99, ticks, 62, 45, 102, 45);
    }, new Part(0, 0, 31, 54, Way.RIGHT, 0, 0.25), new Part(31, 18, 31, 23, Way.DOWN, 0.25, 0.25), new Part(31, 41, 31, 11, Way.RIGHT, 0.25, 0.75),
            new Part(62, 0, 41, 54, Way.RIGHT, 0.75, 1));

    /** The boiler and turbine run while there is fire. Bubbles rise in the water, steam runs to the turbine and current to the store. */
    public static final Diagram GENERATOR = new Diagram("generator", (g, x, y, progress, ticks) -> {
        if (progress <= 0) return;
        for (int i = 0; i < 4; i++) {
            int up = (ticks / 3 + i * 3) % 8, left = x + 7 + i * 5 + (up / 2 % 2);
            if (up < 7) g.fill(left, y + 11 - up, left + (up < 4 ? 1 : 2), y + 12 - up, up < 4 ? BUBBLE : WHITE);
        }
        flow(g, x, y, WHITE, 1, ticks, 31, 8, 62, 8, 62, 21);
        flow(g, x, y, CURRENT, 1, ticks, 77, 33, 121, 33);
        Theme.draw(g, "rotor_" + ticks % 6, x + 53, y + 24);
    }, new Part(0, 0, 121, 54, Way.RIGHT, 0, 0));

    /** The broken part and the materials run in, the disc turns under its arm, and the mended part runs out. */
    public static final Diagram BENCH = new Diagram("bench", (g, x, y, progress, ticks) -> {
        if (progress < 0.3) return;
        flow(g, x, y, CURRENT, 1, ticks, 0, 15, 33, 15);
        flow(g, x, y, CURRENT, 1, ticks, 26, 30, 26, 22, 34, 22);
        flow(g, x, y, CURRENT, 1, ticks, 66, 30, 66, 22, 58, 22);
        flow(g, x, y, CURRENT, share(progress, 0.7, 1) * 0.99, ticks, 61, 15, 107, 15);
        Theme.draw(g, "platter_" + ticks / 2 % 4, x + 33, y + 2);
        int lean = ticks / 5 % 4;
        Theme.draw(g, "arm_" + (lean == 3 ? 1 : lean), x + 51, y + 3);
    }, new Part(0, 0, 33, 31, Way.RIGHT, 0, 0.3), new Part(62, 21, 10, 10, Way.UP, 0, 0.3), new Part(33, 0, 29, 31, Way.DOWN, 0.3, 0.3), new Part(62, 0, 46, 21, Way.RIGHT, 0.7, 1));

    /** Two jaws close on the matter until it glows, then open to let it out. */
    public static final Diagram CONDENSER = new Diagram("condenser", (g, x, y, progress, ticks) -> {
        int shut = (int) Math.round(5 * Maths.clamp(progress < 0.8 ? (progress - 0.3) / 0.3 : (1 - progress) / 0.2, 0, 1));
        if (progress >= 0.3) flow(g, x, y, PALE, 1, ticks, 0, 19, 34, 19);
        flow(g, x, y, PALE, share(progress, 0.8, 1) * 0.99, ticks, 57, 19, 91, 19);
        if (progress >= 0.6) {
            int heat = ticks / 3 % 6;
            Theme.draw(g, "core_" + (heat > 3 ? 6 - heat : heat), x + 40, y + 15);
        }
        Theme.draw(g, "jaw_top", x + 35, y + shut);
        Theme.draw(g, "jaw_bottom", x + 35, y + 30 - shut);
    }, new Part(0, 0, 34, 34, Way.RIGHT, 0, 0.3), new Part(34, 0, 23, 34, Way.DOWN, 0.6, 0.6), new Part(57, 0, 34, 34, Way.RIGHT, 0.8, 1));

    /** A beam goes down past the sample and leaves it as data. */
    public static final Diagram SCANNER = new Diagram("scanner", (g, x, y, progress, ticks) -> {
        if (progress >= 0.15) flow(g, x, y, PALE, 1, ticks, 0, 19, 17, 19);
        flow(g, x, y, PALE, share(progress, 0.85, 1) * 0.99, ticks, 55, 19, 72, 19);
        if (progress <= 0.15 || progress >= 0.85) return;
        int at = y + 7 + (int) Math.round(20 * share(progress, 0.15, 0.85));
        g.fill(x + 20, at, x + 52, at + 1, TEAL);
        g.fill(x + 24, at, x + 48, at + 1, WHITE);
    }, new Part(0, 0, 17, 34, Way.RIGHT, 0, 0.15), new Part(20, 7, 32, 21, Way.DOWN, 0.15, 0.85), new Part(55, 0, 17, 34, Way.RIGHT, 0.85, 1));

    /** A beam between two rails rides on the block that grows under it. */
    public static final Diagram REPLICATOR = new Diagram("replicator", (g, x, y, progress, ticks) -> {
        if (progress >= 0.15) flow(g, x, y, CURRENT, 1, ticks, 0, 19, 18, 19);
        flow(g, x, y, PALE, share(progress, 0.85, 1) * 0.99, ticks, 54, 19, 72, 19);
        if (progress <= 0.15 || progress >= 0.85) return;
        int at = y + 26 - (int) Math.round(15 * share(progress, 0.15, 0.85));
        g.fill(x + 24, at, x + 48, at + 1, PALE);
        g.fill(x + 24, at - 1, x + 27, at + 2, WHITE);
        g.fill(x + 45, at - 1, x + 48, at + 2, WHITE);
    }, new Part(0, 0, 18, 34, Way.RIGHT, 0, 0.15), new Part(25, 7, 1, 21, Way.UP, 0.15, 0.15), new Part(46, 7, 1, 21, Way.UP, 0.15, 0.15),
            new Part(29, 12, 14, 15, Way.UP, 0.15, 0.85), new Part(54, 0, 18, 34, Way.RIGHT, 0.85, 1));

    /** The further the coolant has run, the colder it is. */
    public static final Diagram COOLANT = new Diagram("coil", STILL, new Part(0, 0, 160, 12, Way.RIGHT, 0, 1));
}
