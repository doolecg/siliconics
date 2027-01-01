package dev.siliconics.client;

import dev.siliconics.mc.Verts;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.siliconics.ChemicalItem;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.core.ResKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Draws a chemical as a flat square of its own picture and colour. Which one it is, an item model cannot tell. */
public final class ChemicalItemRenderer extends BlockEntityWithoutLevelRenderer {
    public ChemicalItemRenderer() { super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels()); }

    @Override public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        ResKey key = ChemicalItem.key(stack);
        if (key == null) return;
        TextureAtlasSprite sprite = Diagram.sprite(key);
        VertexConsumer buffer = buffers.getBuffer(Sheets.translucentItemSheet());
        int colour = Diagram.colour(key, null, null);
        float[] corners = {0, 1, 0, 0, 1, 0, 1, 1};
        for (int i = 0; i < 8; i += 2) {
            float x = corners[i], y = corners[i + 1];
            Verts.on(buffer).addVertex(pose.last(), x, y, 0.5f).setColor(colour).setUv(sprite.getU(x), sprite.getV(1 - y)).setOverlay(overlay).setLight(light).setNormal(pose.last(), 0, 0, 1);
        }
    }
}
