package dev.siliconics.mc;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

/**
 * Lines and boxes drawn in the world for one tick, as newer lines have them. What is added during a client tick is drawn
 * every frame until the end of the next one.
 */
public final class Gizmos {
    /** A straight line in the world. */
    public static final class Line {
        private final Vec3 from, to;
        private final int colour;
        private final float width;
        private boolean onTop;

        private Line(Vec3 from, Vec3 to, int colour, float width) {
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

    public static Line line(Vec3 from, Vec3 to, int colour, float width) {
        Line line = new Line(from, to, colour, width);
        adding.add(line);
        return line;
    }

    public static Box cuboid(AABB box, GizmoStyle style) {
        List<Line> edges = new ArrayList<>(12);
        double[] x = {box.minX, box.maxX}, y = {box.minY, box.maxY}, z = {box.minZ, box.maxZ};
        for (int a = 0; a < 2; a++) {
            for (int b = 0; b < 2; b++) {
                edges.add(line(new Vec3(x[0], y[a], z[b]), new Vec3(x[1], y[a], z[b]), style.colour(), style.width()));
                edges.add(line(new Vec3(x[a], y[0], z[b]), new Vec3(x[a], y[1], z[b]), style.colour(), style.width()));
                edges.add(line(new Vec3(x[a], y[b], z[0]), new Vec3(x[a], y[b], z[1]), style.colour(), style.width()));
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
     * Draws what the last tick added. The loader calls this after the world was drawn.
     *
     * @param modelView how the world is turned for the camera
     * @param camera where the camera is, which positions are taken from
     */
    public static void draw(Matrix4f modelView, Vec3 camera) {
        if (shown.isEmpty()) return;
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.set(modelView);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        for (boolean onTop : new boolean[] {false, true}) {
            if (onTop) RenderSystem.disableDepthTest();
            // Lines of one width are drawn together, since the width is set for a whole draw.
            List<Float> widths = new ArrayList<>();
            for (Line l : shown) if (l.onTop == onTop && !widths.contains(l.width)) widths.add(l.width);
            for (float width : widths) {
                BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
                for (Line l : shown) if (l.onTop == onTop && l.width == width) vertices(buffer, l, camera);
                MeshData mesh = buffer.build();
                if (mesh == null) continue;
                RenderSystem.lineWidth(width);
                BufferUploader.drawWithShader(mesh);
            }
        }
        RenderSystem.lineWidth(1);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void vertices(BufferBuilder buffer, Line l, Vec3 camera) {
        Vector3f from = l.from.subtract(camera).toVector3f(), to = l.to.subtract(camera).toVector3f();
        Vector3f normal = new Vector3f(to).sub(from);
        if (normal.lengthSquared() > 0) normal.normalize();
        buffer.addVertex(from.x, from.y, from.z).setColor(l.colour).setNormal(normal.x, normal.y, normal.z);
        buffer.addVertex(to.x, to.y, to.z).setColor(l.colour).setNormal(normal.x, normal.y, normal.z);
    }
}
