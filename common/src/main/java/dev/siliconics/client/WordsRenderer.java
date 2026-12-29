package dev.siliconics.client;

import dev.siliconics.practice.Words;
import java.util.List;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.util.ResourceLocation;
import org.jspecify.annotations.Nullable;

/** Draws {@link Words}: lines one below the other, each in its middle, on a dark board if they have one. */
public final class WordsRenderer extends Render<Words> {
    private static final int LINE = 10;

    public WordsRenderer(RenderManager manager) { super(manager); }

    @Override public void doRender(Words words, double x, double y, double z, float yaw, float part) {
        List<Words.Line> lines = words.lines();
        if (lines.isEmpty()) return;
        List<String> texts = lines.stream().map(Words.Line::text).toList();
        int width = texts.stream().mapToInt(getFontRendererFromRenderManager()::getStringWidth).max().orElse(0), height = lines.size() * LINE;
        float scale = (float) words.scale() / 40;
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(-words.rotationYaw, 0, 1, 0);
        GlStateManager.scale(scale, -scale, scale);
        GlStateManager.translate(0, -height, 0);
        GlStateManager.disableLighting();
        // They shine by themselves, at night as well.
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        if (words.board() != 0) {
            GlStateManager.disableCull();
            Gui.drawRect(-width / 2 - 1, -1, width - width / 2 + 1, height, words.board());
            GlStateManager.enableCull();
        }
        // The board and the letters lie in one plane, and the letters have to win.
        GlStateManager.enablePolygonOffset();
        GlStateManager.doPolygonOffset(-1, -10);
        for (int i = 0; i < lines.size(); i++) getFontRendererFromRenderManager().drawString(texts.get(i), -getFontRendererFromRenderManager().getStringWidth(texts.get(i)) / 2, i * LINE, lines.get(i).colour());
        GlStateManager.doPolygonOffset(0, 0);
        GlStateManager.disablePolygonOffset();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }
    @Override protected @Nullable ResourceLocation getEntityTexture(Words words) { return null; }
}
