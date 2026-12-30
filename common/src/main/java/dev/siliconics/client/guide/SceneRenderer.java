package dev.siliconics.client.guide;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.siliconics.client.ClientReg;
import dev.siliconics.client.whole.WholeRenderer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;

/** Draws the blocks of a scene with the game's own block models. */
final class SceneRenderer extends PictureInPictureRenderer<SceneRenderState> {
    private static final int FULL_BRIGHT = 0xF000F0;

    SceneRenderer(MultiBufferSource.BufferSource buffers) { super(buffers); }

    @Override public Class<SceneRenderState> getRenderStateClass() { return SceneRenderState.class; }

    @Override protected void renderToTexture(SceneRenderState view, PoseStack pose) {
        Minecraft mc = Minecraft.getInstance();
        mc.gameRenderer.getLighting().setupFor(Lighting.Entry.ITEMS_3D);
        // The same turns as core's Projection, which places the marks drawn over the picture.
        pose.mulPose(Axis.ZP.rotationDegrees(180));
        pose.mulPose(Axis.XP.rotationDegrees(-view.pitch()));
        pose.mulPose(Axis.YP.rotationDegrees(view.yaw()));
        pose.translate(-view.cx(), -view.cy(), -view.cz());
        var models = mc.getModelManager().getBlockStateModelSet();
        var world = view.world();
        FeatureRenderDispatcher features = mc.gameRenderer.getFeatureRenderDispatcher();
        SubmitNodeCollector out = features.getSubmitNodeStorage();
        world.states.forEach((pos, state) -> {
            float above = world.height(pos, view.time());
            if (above < 0 || state.getRenderShape() != RenderShape.MODEL) return;
            SceneWorld.Baked b = world.baked.computeIfAbsent(pos, p -> {
                List<BlockStateModelPart> parts = new ArrayList<>();
                ClientReg.modelParts.collect(models.get(state), world, p, state, RandomSource.create(state.getSeed(p)), parts);
                boolean seeThrough = parts.stream().anyMatch(part -> (part.materialFlags() & BakedQuad.FLAG_TRANSLUCENT) != 0);
                return new SceneWorld.Baked(parts, seeThrough);
            });
            pose.pushPose();
            pose.translate((float) pos.getX(), pos.getY() + above, (float) pos.getZ());
            WholeRenderer.picture(pose, out, state, pos, view.time());
            if (!b.parts().isEmpty()) out.submitBlockModel(pose, b.seeThrough() ? Sheets.translucentBlockItemSheet() : Sheets.cutoutBlockItemSheet(), b.parts(), new int[0], FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        });
        features.renderAllFeatures();
    }

    @Override protected float getTranslateY(int height, int guiScale) { return height / 2.0F; }
    @Override protected String getTextureLabel() { return "siliconics guide scene"; }
}
