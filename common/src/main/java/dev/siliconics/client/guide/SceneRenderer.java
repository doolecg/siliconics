package dev.siliconics.client.guide;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.whole.WholeRenderer;
import dev.siliconics.mc.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import org.lwjgl.opengl.GL11;

/** Draws the blocks of a scene with the game's own block models, straight into the screen. */
final class SceneRenderer {
    private SceneRenderer() {}

    static void draw(GuiGraphicsExtractor g, SceneRenderState view) {
        var gui = g.gui();
        gui.flush();
        g.enableScissor(view.x0(), view.y0(), view.x1(), view.y1());
        // The scene reaches in front of and behind the page, so it is drawn on a cleared depth and then cleared again,
        // as if it were a flat picture: what is drawn before stays under it and what comes after lies over it.
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        PoseStack pose = gui.pose();
        pose.pushPose();
        pose.translate((view.x0() + view.x1()) / 2f, (view.y0() + view.y1()) / 2f, 0);
        pose.scale(view.scale(), view.scale(), -view.scale());
        // The same turns as core's Projection, which places the marks drawn over the picture.
        pose.mulPose(Axis.ZP.rotationDegrees(180));
        pose.mulPose(Axis.XP.rotationDegrees(-view.pitch()));
        pose.mulPose(Axis.YP.rotationDegrees(view.yaw()));
        pose.translate(-view.cx(), -view.cy(), -view.cz());
        Lighting.setupFor3DItems();
        var buffers = gui.bufferSource();
        var world = view.world();
        world.states.forEach((pos, state) -> {
            float above = world.height(pos, view.time());
            if (above < 0 || state.getRenderShape() != RenderShape.MODEL) return;
            pose.pushPose();
            pose.translate((float) pos.getX(), pos.getY() + above, (float) pos.getZ());
            WholeRenderer.picture(pose, buffers, state, pos, view.time());
            ClientReg.blocks.draw(state, pos, world, pose, buffers, RandomSource.create(state.getSeed(pos)));
            pose.popPose();
        });
        buffers.endBatch();
        pose.popPose();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        g.disableScissor();
    }
}
