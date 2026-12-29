package dev.siliconics.mc;

import net.minecraft.client.renderer.BufferBuilder;
import org.joml.Vector3f;

/**
 * Takes the corners of a drawing one by one, and each of them in this order: place, colour, place in the picture, light, normal.
 * The way a side faces dims its colour as the game dims the sides of its creatures.
 */
public final class VertexConsumer {
    private final BufferBuilder out;
    private final Vector3f at = new Vector3f(), normal = new Vector3f();
    private int colour, light;
    private float u, v;
    VertexConsumer(BufferBuilder out) { this.out = out; }

    public VertexConsumer addVertex(PoseStack.Pose pose, float x, float y, float z) { pose.pose().transformPosition(x, y, z, at); return this; }
    public VertexConsumer setColor(int argb) { colour = argb; return this; }
    public VertexConsumer setUv(float u, float v) { this.u = u; this.v = v; return this; }
    public VertexConsumer setLight(int light) { this.light = light; return this; }
    public void setNormal(PoseStack.Pose pose, float x, float y, float z) {
        pose.pose().transformDirection(x, y, z, normal).normalize();
        float one = Math.max(0, normal.x * 0.16169f + normal.y * 0.80845f - normal.z * 0.56592f), two = Math.max(0, -normal.x * 0.16169f + normal.y * 0.80845f + normal.z * 0.56592f);
        float bright = Math.min(1, (one + two) * 0.6f + 0.4f);
        out.pos(at.x, at.y, at.z).color((colour >> 16 & 255) / 255f * bright, (colour >> 8 & 255) / 255f * bright, (colour & 255) / 255f * bright, (colour >>> 24) / 255f)
                .tex(u, v).lightmap(light >> 16 & 65535, light & 65535).endVertex();
    }
}
