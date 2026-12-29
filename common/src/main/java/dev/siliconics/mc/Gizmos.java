package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.opengl.GL11;

/**
 * Lines and boxes drawn in the world for one tick, as newer lines have them. What is added during a client tick is drawn
 * every frame until the end of the next one.
 */
public final class Gizmos {
    /** A straight line in the world. */
    public static final class Line {
        private final Vec3d from, to;
        private final int colour;
        private final float width;
        private boolean onTop;

        private Line(Vec3d from, Vec3d to, int colour, float width) {
            this.from = from;
            this.to = to;
            this.colour = colour;
            this.width = width;
        }

        /** Drawn over the blocks in front of it, so that it can be followed through walls. */
        public Line setAlwaysOnTop() { onTop = true; return this; }
    }

    /** The twelve edges of a box, which can be lifted over the blocks together. */
    public static final class Box {
        private final List<Line> edges;
        private Box(List<Line> edges) { this.edges = edges; }
        public Box setAlwaysOnTop() { edges.forEach(Line::setAlwaysOnTop); return this; }
    }

    private static List<Line> adding = new ArrayList<>(), shown = List.of();

    private Gizmos() {}

    public static Line line(Vec3d from, Vec3d to, int colour, float width) {
        Line line = new Line(from, to, colour, width);
        adding.add(line);
        return line;
    }

    public static Box cuboid(AxisAlignedBB box, GizmoStyle style) {
        List<Line> edges = new ArrayList<>(12);
        double[] x = {box.minX, box.maxX}, y = {box.minY, box.maxY}, z = {box.minZ, box.maxZ};
        for (int a = 0; a < 2; a++) {
            for (int b = 0; b < 2; b++) {
                edges.add(line(new Vec3d(x[0], y[a], z[b]), new Vec3d(x[1], y[a], z[b]), style.colour(), style.width()));
                edges.add(line(new Vec3d(x[a], y[0], z[b]), new Vec3d(x[a], y[1], z[b]), style.colour(), style.width()));
                edges.add(line(new Vec3d(x[a], y[b], z[0]), new Vec3d(x[a], y[b], z[1]), style.colour(), style.width()));
            }
        }
        return new Box(edges);
    }

    /** Call when the client tick ends: what it added is drawn from then on. */
    public static void endTick() {
        shown = adding;
        adding = new ArrayList<>();
    }

    /**
     * Draws what the last tick added. The loader calls this after the world was drawn, while the game's matrix still has the camera in
     * its middle.
     *
     * @param camera where the camera is, which positions are taken from
     */
    public static void draw(Vec3d camera) {
        if (shown.isEmpty()) return;
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableFog();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        for (boolean onTop : new boolean[] {false, true}) {
            if (onTop) GlStateManager.disableDepth();
            // Lines of one width are drawn together, since the width is set for a whole draw.
            List<Float> widths = new ArrayList<>();
            for (Line l : shown) if (l.onTop == onTop && !widths.contains(l.width)) widths.add(l.width);
            for (float width : widths) {
                GlStateManager.glLineWidth(width);
                buffer.begin(GL11.GL_LINES, DefaultVertexFormats.POSITION_COLOR);
                for (Line l : shown) if (l.onTop == onTop && l.width == width) {
                    end(buffer, l.from.subtract(camera), l.colour);
                    end(buffer, l.to.subtract(camera), l.colour);
                }
                Tessellator.getInstance().draw();
            }
        }
        GlStateManager.glLineWidth(1);
        GlStateManager.enableDepth();
        GlStateManager.disableBlend();
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
    }
    private static void end(BufferBuilder buffer, Vec3d at, int c) { buffer.pos(at.x, at.y, at.z).color(c >> 16 & 255, c >> 8 & 255, c & 255, c >>> 24).endVertex(); }
}
