package dev.siliconics.client.guide;

import dev.siliconics.client.ClientReg;
import dev.siliconics.mc.Axis;
import dev.siliconics.mc.GuiGraphicsExtractor;
import dev.siliconics.mc.PoseStack;
import dev.siliconics.client.whole.WholeRenderer;
import dev.siliconics.mc.RenderShape;
import dev.siliconics.mc.States;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.BlockRenderLayer;
import org.lwjgl.opengl.GL11;

/** Draws the blocks of a scene with the game's own block models, straight into the screen. */
final class SceneRenderer {
    private SceneRenderer() {}

    static void draw(GuiGraphicsExtractor g, SceneRenderState view) {
        var gui = g.gui();
        g.enableScissor(view.x0(), view.y0(), view.x1(), view.y1());
        // The scene reaches in front of and behind the page, so it is drawn on a cleared depth and then cleared again,
        // as if it were a flat picture: what is drawn before stays under it and what comes after lies over it.
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
        PoseStack pose = gui.pose();
        pose.pushPose();
        pose.translate((view.x0() + view.x1()) / 2f, (view.y0() + view.y1()) / 2f, 0);
        pose.scale(view.scale(), view.scale(), -view.scale());
        // The same turns as core's Projection, which places the marks drawn over the picture.
        pose.mulPose(Axis.ZP.rotationDegrees(180));
        pose.mulPose(Axis.XP.rotationDegrees(-view.pitch()));
        pose.mulPose(Axis.YP.rotationDegrees(view.yaw()));
        pose.translate(-view.cx(), -view.cy(), -view.cz());
        var world = view.world();
        Minecraft.getMinecraft().getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        GlStateManager.enableDepth();
        GlStateManager.enableCull();
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        for (BlockRenderLayer layer : BlockRenderLayer.values()) {
            if (layer == BlockRenderLayer.TRANSLUCENT) {
                GlStateManager.enableBlend();
                GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
            } else GlStateManager.disableBlend();
            if (layer == BlockRenderLayer.SOLID) GlStateManager.disableAlpha(); else GlStateManager.enableAlpha();
            buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            world.states.forEach((pos, state) -> {
                float above = world.height(pos, view.time());
                if (above < 0 || States.getRenderShape(state) != RenderShape.MODEL) return;
                buffer.setTranslation(0, above, 0);
                ClientReg.blocks.draw(state, pos, world, layer, buffer);
            });
            buffer.setTranslation(0, 0, 0);
            Tessellator.getInstance().draw();
        }
        // What moves in a large model is not part of any block's model.
        RenderHelper.enableGUIStandardItemLighting();
        world.states.forEach((pos, state) -> {
            float above = world.height(pos, view.time());
            if (above < 0) return;
            pose.pushPose();
            pose.translate(pos.getX(), pos.getY() + above, pos.getZ());
            WholeRenderer.picture(state, view.time());
            pose.popPose();
        });
        RenderHelper.disableStandardItemLighting();
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.color(1, 1, 1, 1);
        pose.popPose();
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
        g.disableScissor();
    }
}
