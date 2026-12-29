package dev.siliconics.client;

import dev.siliconics.ChemicalItem;
import dev.siliconics.client.ui.Diagram;
import dev.siliconics.core.ResKey;
import dev.siliconics.mc.MultiBufferSource;
import dev.siliconics.mc.PoseStack;
import dev.siliconics.mc.RenderType;
import dev.siliconics.mc.VertexConsumer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntityItemStackRenderer;
import net.minecraft.item.ItemStack;

/** Draws a chemical as a flat square of its own picture and colour. Which one it is, an item model cannot tell. */
public final class ChemicalItemRenderer extends TileEntityItemStackRenderer {
    private final MultiBufferSource.BufferSource buffers = new MultiBufferSource.BufferSource();

    @Override public void renderByItem(ItemStack stack, float partialTicks) {
        ResKey key = ChemicalItem.key(stack);
        if (key == null) return;
        TextureAtlasSprite sprite = Diagram.sprite(key);
        PoseStack.Pose pose = new PoseStack().last();
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityTranslucentCull(TextureMap.LOCATION_BLOCKS_TEXTURE));
        int colour = Diagram.colour(key, null, null);
        float[] corners = {0, 1, 0, 0, 1, 0, 1, 1};
        for (int i = 0; i < 8; i += 2) {
            float x = corners[i], y = corners[i + 1];
            buffer.addVertex(pose, x, y, 0.5f).setColor(colour).setUv(sprite.getInterpolatedU(x * 16), sprite.getInterpolatedV((1 - y) * 16)).setLight(0xF000F0).setNormal(pose, 0, 1, 0);
        }
        buffers.endBatch();
    }
}
