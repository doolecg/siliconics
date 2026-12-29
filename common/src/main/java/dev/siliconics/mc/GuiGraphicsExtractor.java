package dev.siliconics.mc;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * The drawing calls of newer lines over {@link GuiGraphics}, which draws at once. Positions and scissors follow
 * {@link #pose()} as they do there; tooltips wait for the end of the frame.
 */
public final class GuiGraphicsExtractor {
    /** How far each {@link #nextStratum()} lifts what follows, above items and their counts. */
    private static final float STRATUM = 160;
    private final GuiGraphics gui;
    private final int mouseX, mouseY;
    private final Pose pose = new Pose();

    public GuiGraphicsExtractor(GuiGraphics gui, int mouseX, int mouseY) {
        this.gui = gui;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
    }

    /** The game's own drawing object, for vanilla calls that take it. */
    public GuiGraphics gui() { return gui; }
    public int mouseX() { return mouseX; }
    public int mouseY() { return mouseY; }
    public float partialTicks() { return Minecraft.getMinecraft().getRenderPartialTicks(); }
    public int guiWidth() { return gui.guiWidth(); }
    public int guiHeight() { return gui.guiHeight(); }
    public Pose pose() { return pose; }

    /** Everything after this is drawn over everything before it. */
    public void nextStratum() {
        gui.pose().translate(0, 0, STRATUM);
    }

    public void enableScissor(int x0, int y0, int x1, int y1) {
        var m = gui.pose().last().pose();
        Vector3f a = m.transformPosition(x0, y0, 0, new Vector3f()), b = m.transformPosition(x1, y1, 0, new Vector3f());
        gui.enableScissor(Math.round(Math.min(a.x, b.x)), Math.round(Math.min(a.y, b.y)), Math.round(Math.max(a.x, b.x)), Math.round(Math.max(a.y, b.y)));
    }
    public void disableScissor() { gui.disableScissor(); }

    public void fill(int x0, int y0, int x1, int y1, int colour) { gui.fill(x0, y0, x1, y1, colour); }
    public void fill(GuiPipeline pipeline, int x0, int y0, int x1, int y1, int colour) { gui.fill(x0, y0, x1, y1, colour); }
    public void fillGradient(int x0, int y0, int x1, int y1, int from, int to) { gui.fillGradient(x0, y0, x1, y1, from, to); }
    public void horizontalLine(int x0, int x1, int y, int colour) { gui.hLine(x0, x1, y, colour); }
    public void verticalLine(int x, int y0, int y1, int colour) { gui.vLine(x, y0, y1, colour); }
    public void outline(int x, int y, int w, int h, int colour) { gui.renderOutline(x, y, w, h, colour); }
    public void textHighlight(int x0, int y0, int x1, int y1, boolean invertText) {
        if (invertText) gui.invert(x0, y0, x1, y1);
        else gui.fill(x0, y0, x1, y1, 0x800000FF);
    }

    public void text(FontRenderer font, @Nullable String text, int x, int y, int colour) { text(font, text, x, y, colour, true); }
    public void text(FontRenderer font, @Nullable String text, int x, int y, int colour, boolean shadow) { if (text != null && alpha(colour)) gui.drawString(font, text, x, y, colour, shadow); }
    public void text(FontRenderer font, FormattedCharSequence text, int x, int y, int colour) { text(font, text, x, y, colour, true); }
    public void text(FontRenderer font, FormattedCharSequence text, int x, int y, int colour, boolean shadow) { if (alpha(colour)) gui.drawString(font, text, x, y, colour, shadow); }
    public void text(FontRenderer font, Component text, int x, int y, int colour) { text(font, text, x, y, colour, true); }
    public void text(FontRenderer font, Component text, int x, int y, int colour, boolean shadow) { if (alpha(colour)) gui.drawString(font, text, x, y, colour, shadow); }
    public void centeredText(FontRenderer font, String text, int x, int y, int colour) { text(font, text, x - Fonts.width(font, text) / 2, y, colour); }
    public void centeredText(FontRenderer font, Component text, int x, int y, int colour) { FormattedCharSequence s = text.getVisualOrderText(); text(font, s, x - Fonts.width(font, s) / 2, y, colour); }
    public void centeredText(FontRenderer font, FormattedCharSequence text, int x, int y, int colour) { text(font, text, x - Fonts.width(font, text) / 2, y, colour); }
    /** Returns the line below the last one drawn. */
    public int textWithWordWrap(FontRenderer font, FormattedText text, int x, int y, int width, int colour) { return textWithWordWrap(font, text, x, y, width, colour, true); }
    public int textWithWordWrap(FontRenderer font, FormattedText text, int x, int y, int width, int colour, boolean shadow) {
        for (FormattedCharSequence line : Fonts.split(font, text, width)) {
            text(font, line, x, y, colour, shadow);
            y += 9;
        }
        return y;
    }
    /** Newer lines skip text with no alpha at all, where 1.12.2 would draw it opaque. */
    private static boolean alpha(int colour) { return (colour >>> 24) != 0; }

    public void blit(GuiPipeline pipeline, ResourceLocation texture, int x, int y, float u, float v, int w, int h, int textureW, int textureH) {
        gui.blit(texture, x, y, w, h, u, v, w, h, textureW, textureH);
    }
    public void blit(GuiPipeline pipeline, ResourceLocation texture, int x, int y, float u, float v, int w, int h, int uw, int vh, int textureW, int textureH) {
        gui.blit(texture, x, y, w, h, u, v, uw, vh, textureW, textureH);
    }
    public void blitSprite(GuiPipeline pipeline, TextureAtlasSprite sprite, int x, int y, int w, int h) { gui.blit(x, y, w, h, sprite, -1); }
    public void blitSprite(GuiPipeline pipeline, TextureAtlasSprite sprite, int x, int y, int w, int h, int colour) {
        gui.blit(x, y, w, h, sprite, colour);
    }

    public void item(ItemStack stack, int x, int y) { gui.renderItem(stack, x, y); }
    public void fakeItem(ItemStack stack, int x, int y) { gui.renderFakeItem(stack, x, y); }
    public void itemDecorations(FontRenderer font, ItemStack stack, int x, int y) { gui.renderItemDecorations(font, stack, x, y, null); }
    public void itemDecorations(FontRenderer font, ItemStack stack, int x, int y, @Nullable String count) { gui.renderItemDecorations(font, stack, x, y, count); }

    /** Shown at the pointer once the frame is drawn. The first tooltip of a frame wins, as on newer lines. */
    public void setComponentTooltipForNextFrame(FontRenderer font, List<Component> lines, int x, int y) {
        tooltip(lines.stream().map(Component::getVisualOrderText).toList(), font, x, y);
    }
    public void setTooltipForNextFrame(FontRenderer font, List<? extends FormattedCharSequence> lines, int x, int y) { tooltip(List.copyOf(lines), font, x, y); }
    public void setTooltipForNextFrame(FontRenderer font, Component text, int x, int y) { tooltip(List.of(text.getVisualOrderText()), font, x, y); }
    public void setTooltipForNextFrame(Component text, int x, int y) { tooltip(List.of(text.getVisualOrderText()), Minecraft.getMinecraft().fontRenderer, x, y); }
    public void setTooltipForNextFrame(FontRenderer font, ItemStack stack, int x, int y) {
        setComponentTooltipForNextFrame(font, Screen.getTooltipFromItem(Minecraft.getMinecraft(), stack), x, y);
    }
    private void tooltip(List<FormattedCharSequence> lines, FontRenderer font, int x, int y) { gui.tooltip(lines, x, y); }

    /** The 2D pose calls of newer lines, over the pose stack. */
    public final class Pose {
        public Pose pushMatrix() { gui.pose().pushPose(); return this; }
        public Pose popMatrix() { gui.pose().popPose(); return this; }
        public Pose translate(float x, float y) { gui.pose().translate(x, y, 0); return this; }
        public Pose scale(float x, float y) { gui.pose().scale(x, y, 1); return this; }
        public Pose scale(float s) { return scale(s, s); }
        /** Turns by {@code radians}, clockwise on the screen. */
        public Pose rotate(float radians) { gui.pose().mulPose(Axis.ZP.rotation(radians)); return this; }
    }
}
