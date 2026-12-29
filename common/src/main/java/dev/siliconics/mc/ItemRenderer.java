package dev.siliconics.mc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.ItemStack;
import org.joml.Vector3f;

/** Draws items in the world with the game's own models. */
public final class ItemRenderer {
    /** Whether it is drawn as a block with a depth, or flat. */
    public boolean solid(ItemStack stack) { return Minecraft.getMinecraft().getRenderItem().getItemModelWithOverrides(stack, null, null).isGui3d(); }

    public void renderStatic(ItemStack stack, ItemDisplayContext context, int light, PoseStack pose, MultiBufferSource buffers) {
        if (stack.isEmpty()) return;
        if (buffers instanceof MultiBufferSource.BufferSource all) all.endBatch();
        // In the world the light comes from the sky, however the item lies.
        if (context != ItemDisplayContext.GUI) RenderHelper.enableStandardItemLighting();
        GlStateManager.pushMatrix();
        PoseStack.multiply(pose.last().pose());
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 65535, light >> 16 & 65535);
        // An icon pressed flat on a screen has sides of very different lengths, which rescaling alone would leave dark.
        GlStateManager.enableNormalize();
        GlStateManager.color(1, 1, 1, 1);
        if (context == ItemDisplayContext.GUI) {
            // The lamps stand where the matrix puts them, so they are set up without the part that flattens the icon.
            GlStateManager.pushMatrix();
            Vector3f size = pose.last().pose().getScale(new Vector3f());
            GlStateManager.scale(1 / size.x, 1 / size.y, 1 / size.z);
            RenderHelper.enableGUIStandardItemLighting();
            GlStateManager.popMatrix();
        }
        Minecraft.getMinecraft().getRenderItem().renderItem(stack, context.type);
        RenderHelper.enableStandardItemLighting();
        GlStateManager.disableNormalize();
        GlStateManager.popMatrix();
    }
}
