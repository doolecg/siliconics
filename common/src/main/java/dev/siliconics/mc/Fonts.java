package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;

/** Measuring, cutting and drawing of texts. */
public final class Fonts {
    private Fonts() {}

    public static int width(FontRenderer font, String text) { return font.getStringWidth(text); }
    public static int width(FontRenderer font, FormattedText text) { return font.getStringWidth(text.drawn()); }
    public static int width(FontRenderer font, FormattedCharSequence text) { return font.getStringWidth(text.coded()); }
    public static String plainSubstrByWidth(FontRenderer font, String text, int width) { return font.trimStringToWidth(text, width); }

    public static List<FormattedCharSequence> split(FontRenderer font, FormattedText text, int width) {
        List<FormattedCharSequence> out = new ArrayList<>();
        for (String line : lines(font, text.drawn(), width)) out.add(new FormattedCharSequence(line));
        return out;
    }
    public static Splitter getSplitter(FontRenderer font) { return new Splitter(font); }
    public record Splitter(FontRenderer font) {
        public List<FormattedText> splitLines(FormattedText text, int width, Style style) {
            List<FormattedText> out = new ArrayList<>();
            for (String line : lines(font, text.drawn(), width)) out.add(Component.literal(plain(line)));
            return out;
        }
    }
    private static String plain(String coded) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < coded.length(); i++) if (coded.charAt(i) == '\u00a7') i++; else out.append(coded.charAt(i));
        return out.toString();
    }

    /** Breaks a text at line ends and, where it is too wide, at spaces. Each line starts with the codes that were on at its place. */
    private static List<String> lines(FontRenderer font, String text, int width) {
        List<String> out = new ArrayList<>();
        String on = "";
        for (String line : text.split("\n", -1)) {
            while (true) {
                int fits = font.trimStringToWidth(on + line, Math.max(1, width)).length() - on.length();
                if (fits >= line.length()) { out.add(on + line); on = active(on + line); break; }
                // At least one letter goes on every line, or this would never end.
                int cut = Math.max(fits, first(line)), space = line.charAt(cut) == ' ' ? cut : line.lastIndexOf(' ', cut);
                boolean word = space > 0;
                String head = line.substring(0, word ? space : cut);
                out.add(on + head);
                on = active(on + head);
                line = line.substring(word ? space + 1 : cut);
            }
        }
        // A line end that closes the text starts no new line.
        if (out.size() > 1 && text.endsWith("\n")) out.remove(out.size() - 1);
        return out;
    }
    private static int first(String line) {
        int i = 0;
        while (i + 2 < line.length() && line.charAt(i) == '\u00a7') i += 2;
        return i + 1;
    }
    private static String active(String coded) {
        String colour = "", more = "";
        for (int i = 0; i + 1 < coded.length(); i++) {
            if (coded.charAt(i) != '\u00a7') continue;
            char c = Character.toLowerCase(coded.charAt(++i));
            if (c == 'r') colour = more = "";
            else if ("0123456789abcdef".indexOf(c) >= 0 || Palette.colour(c) >= 0) { colour = "\u00a7" + c; more = ""; }
            else if ("klmno".indexOf(c) >= 0) more += "\u00a7" + c;
        }
        return colour + more;
    }

    /** Draws one line and says where it ends. */
    public static int draw(FontRenderer font, String coded, float x, float y, int colour, boolean shadow) {
        int at = 0;
        int now = colour;
        String more = "";
        for (int i = 0; i + 1 < coded.length(); i++) {
            if (coded.charAt(i) != '\u00a7') continue;
            char c = coded.charAt(i + 1);
            int own = Palette.colour(c);
            if (own >= 0 || c == 'r' && now != colour) {
                x = piece(font, more + coded.substring(at, i), x, y, now, shadow);
                now = own >= 0 ? colour & 0xFF000000 | own : colour;
                at = i + 2;
            }
            i++;
        }
        return (int) piece(font, coded.substring(at), x, y, now, shadow);
    }
    private static float piece(FontRenderer font, String text, float x, float y, int colour, boolean shadow) {
        if (text.isEmpty()) return x;
        font.drawString(text, x, y, colour, shadow);
        return x + font.getStringWidth(text);
    }

    /** Draws one line in the world, a little in front of what it lies on, with full light. */
    public static void drawInWorld(FontRenderer font, FormattedCharSequence line, float x, float y, int colour, PoseStack pose, MultiBufferSource buffers) {
        if (buffers instanceof MultiBufferSource.BufferSource all) all.endBatch();
        GlStateManager.pushMatrix();
        PoseStack.multiply(pose.last().pose());
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enablePolygonOffset();
        GlStateManager.doPolygonOffset(-1, -10);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        draw(font, line.coded(), x, y, colour, false);
        GlStateManager.doPolygonOffset(0, 0);
        GlStateManager.disablePolygonOffset();
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.popMatrix();
    }
}
