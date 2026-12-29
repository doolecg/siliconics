package dev.siliconics.mc;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.ResourceLocation;
import org.jspecify.annotations.Nullable;
import org.lwjgl.input.Mouse;

/** What the client is asked for, by the names of newer versions. */
public final class Clients {
    private Clients() {}

    public static final class Window {
        private final ScaledResolution size;
        private Window(Minecraft mc) { size = new ScaledResolution(mc); }
        public int getGuiScaledWidth() { return size.getScaledWidth(); }
        public int getGuiScaledHeight() { return size.getScaledHeight(); }
        public int getGuiScale() { return size.getScaleFactor(); }
    }
    private static Window window;
    private static int wide, tall, scale;
    public static Window getWindow(Minecraft mc) {
        if (window == null || wide != mc.displayWidth || tall != mc.displayHeight || scale != mc.gameSettings.guiScale) {
            window = new Window(mc);
            wide = mc.displayWidth;
            tall = mc.displayHeight;
            scale = mc.gameSettings.guiScale;
        }
        return window;
    }
    /** Where the pointer is, in pixels of the window as it is scaled. */
    public static double mouseX() { return (double) Mouse.getX() / getWindow(Minecraft.getMinecraft()).getGuiScale(); }
    public static double mouseY() { Minecraft mc = Minecraft.getMinecraft(); return (double) (mc.displayHeight - Mouse.getY() - 1) / getWindow(mc).getGuiScale(); }

    public static void setScreen(Minecraft mc, @Nullable GuiScreen to) { mc.displayGuiScreen(to); }
    public static Reader openAsReader(ResourceLocation id) throws IOException { return new InputStreamReader(Minecraft.getMinecraft().getResourceManager().getResource(id).getInputStream(), StandardCharsets.UTF_8); }
    /** A resource, or nothing when no pack has it. */
    public static Optional<InputStream> resource(ResourceLocation id) {
        try {
            return Optional.of(Minecraft.getMinecraft().getResourceManager().getResource(id).getInputStream());
        } catch (IOException e) {
            return Optional.empty();
        }
    }
    public static TextureAtlasSprite sprite(ResourceLocation id) { return Minecraft.getMinecraft().getTextureMapBlocks().getAtlasSprite(id.toString()); }
}
