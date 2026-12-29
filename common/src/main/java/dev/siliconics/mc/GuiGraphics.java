package dev.siliconics.mc;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

/** Draws in a window, at once. */
public final class GuiGraphics {
    private final Minecraft mc = Minecraft.getMinecraft();
    private final PoseStack pose = new PoseStack.Window();
    private static final Deque<int[]> CUTS = new ArrayDeque<>();
    /** The first words asked for in a frame, shown at the pointer when it ends. */
    private static @Nullable List<FormattedCharSequence> waiting;
    private static int waitingX, waitingY;

    public PoseStack pose() { return pose; }
    public int guiWidth() { return Clients.getWindow(mc).getGuiScaledWidth(); }
    public int guiHeight() { return Clients.getWindow(mc).getGuiScaledHeight(); }

    /** In pixels of the window, whatever the matrix is. */
    public void enableScissor(int x0, int y0, int x1, int y1) {
        int[] over = CUTS.peekLast();
        cut(over == null ? new int[] {x0, y0, x1, y1} : new int[] {Math.max(x0, over[0]), Math.max(y0, over[1]), Math.min(x1, over[2]), Math.min(y1, over[3])});
    }
    private void cut(int[] to) { CUTS.addLast(to); apply(to); }
    private void apply(int[] c) {
        int scale = Clients.getWindow(mc).getGuiScale();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(c[0] * scale, mc.displayHeight - c[3] * scale, Math.max(0, c[2] - c[0]) * scale, Math.max(0, c[3] - c[1]) * scale);
    }
    public void disableScissor() {
        CUTS.pollLast();
        int[] over = CUTS.peekLast();
        if (over == null) GL11.glDisable(GL11.GL_SCISSOR_TEST); else apply(over);
    }
    /** Whether this place is outside of what may be drawn on. */
    boolean cut(int x, int y) { int[] c = CUTS.peekLast(); return c != null && (x < c[0] || y < c[1] || x >= c[2] || y >= c[3]); }

    public void fill(int x0, int y0, int x1, int y1, int colour) { Gui.drawRect(x0, y0, x1, y1, colour); GlStateManager.color(1, 1, 1, 1); }
    public void hLine(int x0, int x1, int y, int colour) { fill(Math.min(x0, x1), y, Math.max(x0, x1) + 1, y + 1, colour); }
    public void vLine(int x, int y0, int y1, int colour) { fill(x, Math.min(y0, y1) + 1, x + 1, Math.max(y0, y1), colour); }
    public void renderOutline(int x, int y, int w, int h, int colour) {
        fill(x, y, x + w, y + 1, colour);
        fill(x, y + h - 1, x + w, y + h, colour);
        fill(x, y + 1, x + 1, y + h - 1, colour);
        fill(x + w - 1, y + 1, x + w, y + h - 1, colour);
    }
    public void fillGradient(int x0, int y0, int x1, int y1, int from, int to) {
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        corner(b, x1, y0, from);
        corner(b, x0, y0, from);
        corner(b, x0, y1, to);
        corner(b, x1, y1, to);
        Tessellator.getInstance().draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
    }
    private static void corner(BufferBuilder b, int x, int y, int c) { b.pos(x, y, 0).color(c >> 16 & 255, c >> 8 & 255, c & 255, c >>> 24).endVertex(); }
    /** Turns the colours of what is drawn there, as for chosen text. */
    public void invert(int x0, int y0, int x1, int y1) {
        GlStateManager.color(0, 0, 1, 1);
        GlStateManager.disableTexture2D();
        GlStateManager.enableColorLogic();
        GlStateManager.colorLogicOp(GlStateManager.LogicOp.OR_REVERSE);
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        b.pos(x0, y1, 0).endVertex();
        b.pos(x1, y1, 0).endVertex();
        b.pos(x1, y0, 0).endVertex();
        b.pos(x0, y0, 0).endVertex();
        Tessellator.getInstance().draw();
        GlStateManager.disableColorLogic();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
    }

    public int drawString(FontRenderer font, String text, int x, int y, int colour, boolean shadow) { return after(Fonts.draw(font, text, x, y, colour, shadow)); }
    public int drawString(FontRenderer font, FormattedCharSequence text, int x, int y, int colour, boolean shadow) { return drawString(font, text.coded(), x, y, colour, shadow); }
    public int drawString(FontRenderer font, Component text, int x, int y, int colour, boolean shadow) { return drawString(font, text.drawn(), x, y, colour, shadow); }
    private static int after(int x) { GlStateManager.color(1, 1, 1, 1); return x; }

    private static void pictures() {
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
    }
    /** @param u and v where the piece starts on a picture of {@code textureW} by {@code textureH}, and {@code uw}, {@code vh} how large it is there */
    public void blit(ResourceLocation texture, int x, int y, int w, int h, float u, float v, int uw, int vh, int textureW, int textureH) {
        mc.getTextureManager().bindTexture(texture);
        pictures();
        Gui.drawScaledCustomSizeModalRect(x, y, u, v, uw, vh, w, h, textureW, textureH);
    }
    /** A picture of the block atlas. */
    public void blit(int x, int y, int w, int h, TextureAtlasSprite sprite, int colour) {
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        pictures();
        BufferBuilder b = Tessellator.getInstance().getBuffer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        int r = colour >> 16 & 255, g = colour >> 8 & 255, blue = colour & 255, a = colour >>> 24;
        b.pos(x, y + h, 0).tex(sprite.getMinU(), sprite.getMaxV()).color(r, g, blue, a).endVertex();
        b.pos(x + w, y + h, 0).tex(sprite.getMaxU(), sprite.getMaxV()).color(r, g, blue, a).endVertex();
        b.pos(x + w, y, 0).tex(sprite.getMaxU(), sprite.getMinV()).color(r, g, blue, a).endVertex();
        b.pos(x, y, 0).tex(sprite.getMinU(), sprite.getMinV()).color(r, g, blue, a).endVertex();
        Tessellator.getInstance().draw();
    }

    public void renderItem(ItemStack stack, int x, int y) { item(mc.player, stack, x, y); }
    public void renderFakeItem(ItemStack stack, int x, int y) { item(null, stack, x, y); }
    private void item(@Nullable EntityLivingBase holder, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) return;
        RenderHelper.enableGUIStandardItemLighting();
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableDepth();
        mc.getRenderItem().renderItemAndEffectIntoGUI(holder, stack, x, y);
        GlStateManager.disableRescaleNormal();
        RenderHelper.disableStandardItemLighting();
        pictures();
    }
    public void renderItemDecorations(FontRenderer font, ItemStack stack, int x, int y, @Nullable String count) {
        mc.getRenderItem().renderItemOverlayIntoGUI(font, stack, x, y, count);
        GlStateManager.disableLighting();
        GlStateManager.enableDepth();
        pictures();
    }

    /** Shows words at the pointer when the frame ends. The first of a frame win. */
    void tooltip(List<FormattedCharSequence> lines, int x, int y) {
        if (waiting != null || lines.isEmpty()) return;
        waiting = List.copyOf(lines);
        waitingX = x;
        waitingY = y;
    }
    /** Ends the frame of a window. */
    public void finish() {
        List<FormattedCharSequence> lines = waiting;
        waiting = null;
        if (lines != null) renderTooltip(mc.fontRenderer, lines, waitingX, waitingY);
    }
    public void renderTooltip(FontRenderer font, Component line, int x, int y) { renderTooltip(font, List.of(line.getVisualOrderText()), x, y); }
    public void renderTooltip(FontRenderer font, List<FormattedCharSequence> lines, int x, int y) {
        int width = guiWidth(), height = guiHeight(), wide = Math.min(widest(font, lines), Math.max(80, width - 24));
        List<FormattedCharSequence> all = new ArrayList<>();
        for (FormattedCharSequence line : lines) all.addAll(Fonts.split(font, new FormattedText() {
            @Override public String getString() { return line.coded(); }
            @Override public String coded() { return line.coded(); }
        }, wide));
        wide = widest(font, all);
        int tall = all.size() == 1 ? 8 : 10 * all.size(), left = x + 12, top = y - 12;
        if (left + wide + 4 > width) left = Math.max(x - 16 - wide, 4);
        top = Math.max(4, Math.min(top, height - tall - 6));
        GlStateManager.disableDepth();
        GlStateManager.disableLighting();
        pose.pushPose();
        pose.translate(0, 0, 400);
        int back = 0xF0100010, from = 0x505000FF, to = 0x5028007F, r = left + wide, b = top + tall;
        fill(left - 3, top - 4, r + 3, top - 3, back);
        fill(left - 3, b + 3, r + 3, b + 4, back);
        fill(left - 3, top - 3, r + 3, b + 3, back);
        fill(left - 4, top - 3, left - 3, b + 3, back);
        fill(r + 3, top - 3, r + 4, b + 3, back);
        fillGradient(left - 3, top - 2, left - 2, b + 2, from, to);
        fillGradient(r + 2, top - 2, r + 3, b + 2, from, to);
        fill(left - 3, top - 3, r + 3, top - 2, from);
        fill(left - 3, b + 2, r + 3, b + 3, to);
        for (int i = 0; i < all.size(); i++) drawString(font, all.get(i), left, top + i * 10 + (i > 0 ? 2 : 0), 0xFFFFFFFF, true);
        pose.popPose();
        GlStateManager.enableDepth();
    }
    private static int widest(FontRenderer font, List<FormattedCharSequence> lines) { return lines.stream().mapToInt(l -> Fonts.width(font, l)).max().orElse(0); }
}
