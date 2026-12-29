package dev.siliconics.mc;

import net.minecraft.util.text.TextFormatting;
import org.jspecify.annotations.Nullable;

/** How a text looks. Its colour is one of the game's sixteen or, in the mod's own windows, any other. */
public record Style(@Nullable TextFormatting color, int rgb, boolean bold, boolean italic, boolean underlined, @Nullable ClickEvent click) {
    public static final Style EMPTY = new Style(null, -1, false, false, false, null);

    public Style withColor(TextFormatting c) { return new Style(c, -1, bold, italic, underlined, click); }
    /** Any colour. Where only the game's own sixteen can be shown, the nearest of them stands for it. */
    public Style withRgb(int c) { return new Style(nearest(c), c & 0xFFFFFF, bold, italic, underlined, click); }
    public Style withBold(Boolean on) { return new Style(color, rgb, on, italic, underlined, click); }
    public Style withItalic(Boolean on) { return new Style(color, rgb, bold, on, underlined, click); }
    public Style withUnderlined(Boolean on) { return new Style(color, rgb, bold, italic, on, click); }
    public Style withClickEvent(@Nullable ClickEvent c) { return new Style(color, rgb, bold, italic, underlined, c); }

    Style with(TextFormatting f) {
        return switch (f) {
            case BOLD -> withBold(true);
            case ITALIC -> withItalic(true);
            case UNDERLINE -> withUnderlined(true);
            case RESET -> EMPTY;
            default -> f.isColor() ? withColor(f) : this;
        };
    }
    /** What this leaves open is taken from the text around it. */
    Style over(Style around) {
        return new Style(color != null ? color : around.color, color != null ? rgb : around.rgb, bold || around.bold, italic || around.italic, underlined || around.underlined, click != null ? click : around.click);
    }
    /** The codes that switch this on after whatever came before. With {@code own} they may hold those of {@link Palette}. */
    String codes(boolean own) {
        return TextFormatting.RESET + (own && rgb >= 0 ? Palette.code(rgb) : color == null ? "" : color.toString()) + (bold ? TextFormatting.BOLD : "") + (italic ? TextFormatting.ITALIC : "") + (underlined ? TextFormatting.UNDERLINE : "");
    }

    private static final int[] RGB = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};
    /** The nearest of the sixteen colours. */
    static TextFormatting nearest(int rgb) {
        int best = 15, off = Integer.MAX_VALUE;
        for (int i = 0; i < 16; i++) {
            int r = (rgb >> 16 & 255) - (RGB[i] >> 16 & 255), g = (rgb >> 8 & 255) - (RGB[i] >> 8 & 255), b = (rgb & 255) - (RGB[i] & 255), d = r * r + g * g + b * b;
            if (d < off) { off = d; best = i; }
        }
        return TextFormatting.fromColorIndex(best);
    }
}
