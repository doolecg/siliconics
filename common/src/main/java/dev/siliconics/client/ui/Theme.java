package dev.siliconics.client.ui;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.siliconics.Siliconics;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Colours and pictures shared by all screens. Pictures are named regions of one sheet, listed in {@code textures/gui/widgets.json}. */
public final class Theme {
    public static final int TEXT = 0xFFECEFF1, DIM = 0xFFA9B1B9, DARK = 0xFF16181C, PANEL = 0xFF3B4048, SLOT = 0xFF212429, EDGE = 0xFF4D535C,
            OK = 0xFF5FC48A, WARN = 0xFFE2B04A, BAD = 0xFFE0605A, LINK = 0xFF5AA9E6, QUANTUM = 0xFFB99BE0, COPPER = 0xFFA85A2A, GOLD = 0xFFDCB754;

    private static final Identifier SHEET = Siliconics.id("textures/gui/widgets.png");
    private record Region(int x, int y, int w, int h, int left, int top, int right, int bottom) {}
    private static Map<String, Region> regions;
    private static int sheetW = 256, sheetH = 256;

    private Theme() {}

    private static Region region(String name) {
        if (regions == null) load();
        Region r = regions.get(name);
        if (r == null) throw new IllegalArgumentException("No picture named " + name + " in widgets.json");
        return r;
    }

    private static void load() {
        Map<String, Region> out = new HashMap<>();
        try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(Siliconics.id("textures/gui/widgets.json"))) {
            JsonObject root = JsonParser.parseReader(in).getAsJsonObject();
            sheetW = root.get("width").getAsInt();
            sheetH = root.get("height").getAsInt();
            for (var e : root.getAsJsonObject("regions").entrySet()) {
                JsonObject r = e.getValue().getAsJsonObject();
                JsonElement b = r.get("border");
                int l = 0, t = 0, ri = 0, bo = 0;
                if (b != null && b.isJsonPrimitive()) l = t = ri = bo = b.getAsInt();
                else if (b != null) {
                    JsonObject o = b.getAsJsonObject();
                    l = o.get("left").getAsInt(); t = o.get("top").getAsInt(); ri = o.get("right").getAsInt(); bo = o.get("bottom").getAsInt();
                }
                out.put(e.getKey(), new Region(r.get("x").getAsInt(), r.get("y").getAsInt(), r.get("w").getAsInt(), r.get("h").getAsInt(), l, t, ri, bo));
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException("Siliconics' screen pictures are missing", e);
        }
        regions = out;
    }

    public static int width(String name) { return region(name).w; }
    public static int height(String name) { return region(name).h; }

    /** Draws a picture at its own size. */
    public static void draw(GuiGraphicsExtractor g, String name, int x, int y) { Region r = region(name); blit(g, x, y, r.w, r.h, r.x, r.y, r.w, r.h); }

    /** Draws a picture at any size. Its border keeps its thickness and its middle stretches. */
    public static void draw(GuiGraphicsExtractor g, String name, int x, int y, int w, int h) {
        Region r = region(name);
        int[] dx = {x, x + r.left, x + w - r.right, x + w}, dy = {y, y + r.top, y + h - r.bottom, y + h};
        int[] sx = {r.x, r.x + r.left, r.x + r.w - r.right, r.x + r.w}, sy = {r.y, r.y + r.top, r.y + r.h - r.bottom, r.y + r.h};
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) {
            blit(g, dx[i], dy[j], dx[i + 1] - dx[i], dy[j + 1] - dy[j], sx[i], sy[j], sx[i + 1] - sx[i], sy[j + 1] - sy[j]);
        }
    }
    private static void blit(GuiGraphicsExtractor g, int x, int y, int w, int h, int u, int v, int uw, int vh) {
        if (w > 0 && h > 0 && uw > 0 && vh > 0) g.blit(RenderPipelines.GUI_TEXTURED, SHEET, x, y, u, v, w, h, uw, vh, sheetW, sheetH);
    }

    private static final int[] DYES = {0xFFE9ECEC, 0xFFF07613, 0xFFBD44B3, 0xFF3AAFD9, 0xFFF8C627, 0xFF70B919, 0xFFED8DAC, 0xFF5A6166,
            0xFF9A9A92, 0xFF158991, 0xFF792AAC, 0xFF35399D, 0xFF724728, 0xFF546D1B, 0xFFA12722, 0xFF1B1B20};
    /** The colour of a dye, 0 to 15. */
    public static int dye(int id) { return DYES[id]; }

    public static void slot(GuiGraphicsExtractor g, int x, int y) { draw(g, "slot", x, y); }

    public enum Level { OK, WARN, BAD, LINK, OFF }
    public static int colour(Level l) { return switch (l) { case OK -> OK; case WARN -> WARN; case BAD -> BAD; case LINK -> LINK; case OFF -> DIM; }; }
    public static void led(GuiGraphicsExtractor g, Level l, int x, int y) { draw(g, switch (l) { case OK -> "led_green"; case WARN -> "led_amber"; case BAD -> "led_red"; case LINK -> "led_blue"; case OFF -> "led_off"; }, x, y); }

    /** A bar filled from the left. {@code share} is 0 to 1. */
    public static void meter(GuiGraphicsExtractor g, double share, Level level, int x, int y, int w) {
        draw(g, "progress_empty", x, y, w, 8);
        int full = (int) Math.round(Math.max(0, Math.min(1, share)) * (w - 2));
        if (full <= 0) return;
        g.enableScissor(x + 1, y, x + 1 + full, y + 8);
        draw(g, switch (level) { case WARN -> "progress_warn"; case BAD -> "progress_bad"; case LINK -> "progress_link"; default -> "progress_full"; }, x, y, w, 8);
        g.disableScissor();
    }

    public static void text(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int colour) { g.text(font, text, x, y, colour, false); }
    public static void textRight(GuiGraphicsExtractor g, Font font, Component text, int right, int y, int colour) { g.text(font, text, right - font.width(text), y, colour, false); }
    /** Cuts text that is too long for its place and ends it with dots. */
    public static Component fit(Font font, Component text, int width) {
        if (font.width(text) <= width) return text;
        return Component.literal(font.plainSubstrByWidth(text.getString(), Math.max(0, width - font.width("..."))) + "...").withStyle(text.getStyle());
    }

    /** A number on a slot at half size, so that large counts fit. */
    public static void slotCount(GuiGraphicsExtractor g, Font font, String count, int x, int y, int colour) {
        g.pose().pushMatrix();
        g.pose().translate(x + 17, y + 17);
        float scale = count.length() > 3 ? 0.5f : 0.75f;
        g.pose().scale(scale, scale);
        g.text(font, count, -font.width(count), -8, colour, true);
        g.pose().popMatrix();
    }
}
