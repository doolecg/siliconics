package dev.siliconics.mc;

import net.minecraft.util.ResourceLocation;

/** How the sides of a drawing in the world are put on the screen. */
public record RenderType(ResourceLocation texture, boolean translucent) {
    public static RenderType entityCutout(ResourceLocation texture) { return new RenderType(texture, false); }
    public static RenderType entityTranslucentCull(ResourceLocation texture) { return new RenderType(texture, true); }
}
