package dev.siliconics.mc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

/** Writes a vertex in the words of newer versions. The normal comes last and ends it. */
public record Verts(VertexConsumer out) {
    public static Verts on(VertexConsumer out) { return new Verts(out); }

    public Verts addVertex(PoseStack.Pose pose, float x, float y, float z) { out.vertex(pose.pose(), x, y, z); return this; }
    public Verts addVertex(PoseStack.Pose pose, Vector3f at) { return addVertex(pose, at.x, at.y, at.z); }
    public Verts addVertex(float x, float y, float z) { out.vertex(x, y, z); return this; }
    public Verts setColor(int argb) { out.color(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24); return this; }
    public Verts setColor(float red, float green, float blue, float alpha) { out.color(red, green, blue, alpha); return this; }
    public Verts setColor(int red, int green, int blue, int alpha) { out.color(red, green, blue, alpha); return this; }
    public Verts setUv(float u, float v) { out.uv(u, v); return this; }
    public Verts setOverlay(int overlay) { out.overlayCoords(overlay); return this; }
    public Verts setLight(int light) { out.uv2(light); return this; }
    public void setNormal(PoseStack.Pose pose, float x, float y, float z) { out.normal(pose.normal(), x, y, z).endVertex(); }
    public void setNormal(PoseStack.Pose pose, Vector3f normal) { setNormal(pose, normal.x, normal.y, normal.z); }
    public void setNormal(float x, float y, float z) { out.normal(x, y, z).endVertex(); }
}
