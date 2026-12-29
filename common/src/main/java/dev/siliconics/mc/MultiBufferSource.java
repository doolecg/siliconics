package dev.siliconics.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.WorldVertexBufferUploader;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

/** Hands out what takes the corners of a drawing, for each way of drawing. */
public interface MultiBufferSource {
    VertexConsumer getBuffer(RenderType type);

    /** Draws what it holds when another way of drawing is asked for, and at the end. */
    final class BufferSource implements MultiBufferSource {
        private final BufferBuilder buffer = new BufferBuilder(1 << 15);
        private final WorldVertexBufferUploader uploader = new WorldVertexBufferUploader();
        private final VertexConsumer corners = new VertexConsumer(buffer);
        private @Nullable RenderType now;
        private float eyeX, eyeY, eyeZ;

        /** Where the eye is, seen from the place that is drawn from. What can be seen through is drawn from the back to the front. */
        public void eye(double x, double y, double z) { eyeX = (float) x; eyeY = (float) y; eyeZ = (float) z; }

        @Override public VertexConsumer getBuffer(RenderType type) {
            if (!type.equals(now)) {
                endBatch();
                now = type;
                buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            }
            return corners;
        }
        public void endBatch() {
            if (now == null) return;
            RenderType type = now;
            now = null;
            if (type.translucent()) buffer.sortVertexData(eyeX, eyeY, eyeZ);
            buffer.finishDrawing();
            Minecraft.getMinecraft().getTextureManager().bindTexture(type.texture());
            RenderHelper.disableStandardItemLighting();
            GlStateManager.enableCull();
            GlStateManager.shadeModel(GL11.GL_SMOOTH);
            GlStateManager.alphaFunc(GL11.GL_GREATER, 0.1f);
            if (type.translucent()) {
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
            } else GlStateManager.disableBlend();
            uploader.draw(buffer);
            GlStateManager.shadeModel(GL11.GL_FLAT);
            GlStateManager.disableBlend();
            RenderHelper.enableStandardItemLighting();
            GlStateManager.color(1, 1, 1, 1);
        }
    }
}
