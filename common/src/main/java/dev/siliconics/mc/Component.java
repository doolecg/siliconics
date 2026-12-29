package dev.siliconics.mc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IllegalFormatException;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import org.jspecify.annotations.Nullable;

/**
 * A text with a style and parts, as newer versions build them. {@link #vanilla()} gives the game's own form of it for chat, names
 * and titles. Changing methods change this object and return it.
 */
public final class Component implements FormattedText {
    /** Turns a key into words on this side. The client puts its language here; a server knows English only. */
    public static Function<String, String> words = net.minecraft.util.text.translation.I18n::translateToLocal;

    private final @Nullable String text, key, fallback;
    private final Object[] args;
    private final List<Component> parts = new ArrayList<>();
    private Style style = Style.EMPTY;

    private Component(@Nullable String text, @Nullable String key, @Nullable String fallback, Object... args) { this.text = text; this.key = key; this.fallback = fallback; this.args = args; }

    public static Component empty() { return literal(""); }
    public static Component literal(String text) { return new Component(text, null, null); }
    public static Component translatable(String key) { return new Component(null, key, null); }
    public static Component translatable(String key, Object... args) { return new Component(null, key, null, args); }
    public static Component translatableWithFallback(String key, String fallback) { return new Component(null, key, fallback); }
    /** One of the game's own texts. */
    public static Component of(ITextComponent from) {
        Component out;
        if (from instanceof TextComponentTranslation t) {
            Object[] args = t.getFormatArgs().clone();
            for (int i = 0; i < args.length; i++) if (args[i] instanceof ITextComponent c) args[i] = of(c);
            out = translatable(t.getKey(), args);
        } else out = literal(from.getUnformattedComponentText());
        var s = from.getStyle();
        out.style = new Style(s.getColor(), -1, s.getBold(), s.getItalic(), s.getUnderlined(),
                s.getClickEvent() == null ? null : new ClickEvent(ClickEvent.Action.valueOf(s.getClickEvent().getAction().name().equals("OPEN_URL") ? "OPEN_URL" : s.getClickEvent().getAction().name().equals("RUN_COMMAND") ? "RUN_COMMAND" : "SUGGEST_COMMAND"), s.getClickEvent().getValue()));
        for (ITextComponent part : from.getSiblings()) out.parts.add(of(part));
        return out;
    }

    public Component copy() {
        Component c = new Component(text, key, fallback, args);
        c.parts.addAll(parts);
        c.style = style;
        return c;
    }
    public Component append(Component part) { parts.add(part); return this; }
    public Component append(String part) { return append(literal(part)); }
    public Component withStyle(TextFormatting format) { style = style.with(format); return this; }
    public Component withStyle(Style with) { style = with.over(style); return this; }
    public Component withStyle(UnaryOperator<Style> change) { style = change.apply(style); return this; }
    public Component withColor(int rgb) { style = style.withRgb(rgb); return this; }
    public Style getStyle() { return style; }

    private String own(boolean coded, boolean drawn, Style around) {
        if (text != null) return text;
        String form = words.apply(key);
        if (form.equals(key) && fallback != null) form = fallback;
        Object[] with = new Object[args.length];
        for (int i = 0; i < args.length; i++) with[i] = args[i] instanceof Component c ? coded ? c.coded(around, drawn) + around.codes(drawn) : c.getString() : args[i];
        try {
            // The language files write every argument as %s, but a number in the place of a %d must still be a number.
            return with.length == 0 && form.indexOf('%') < 0 ? form : String.format(form, with);
        } catch (IllegalFormatException e) {
            return form;
        }
    }
    @Override public String getString() {
        StringBuilder out = new StringBuilder(own(false, false, style));
        for (Component part : parts) out.append(part.getString());
        return out.toString();
    }
    public String getString(int longest) { String all = getString(); return all.length() <= longest ? all : all.substring(0, longest); }
    @Override public String coded() { return coded(Style.EMPTY, false); }
    @Override public String drawn() { return coded(Style.EMPTY, true); }
    private String coded(Style around, boolean drawn) {
        Style now = style.over(around);
        String own = own(true, drawn, now);
        StringBuilder out = new StringBuilder(own.isEmpty() ? "" : (now.equals(Style.EMPTY) ? "" : now.codes(drawn)) + own);
        for (Component part : parts) {
            if (part.style.over(now).equals(Style.EMPTY) && out.indexOf("\u00a7") >= 0) out.append(TextFormatting.RESET);
            out.append(part.coded(now, drawn));
        }
        return out.toString();
    }
    public FormattedCharSequence getVisualOrderText() { return new FormattedCharSequence(drawn()); }

    /** The game's own form. The words are found by whoever reads it, in their language. */
    public ITextComponent vanilla() {
        ITextComponent out;
        if (text != null) out = new TextComponentString(text);
        else if (fallback != null && words.apply(key).equals(key)) out = new TextComponentString(fallback);
        else {
            Object[] with = new Object[args.length];
            for (int i = 0; i < args.length; i++) with[i] = args[i] instanceof Component c ? c.vanilla() : args[i];
            out = new TextComponentTranslation(key, with);
        }
        var s = out.getStyle();
        if (style.color() != null) s.setColor(style.color());
        if (style.bold()) s.setBold(true);
        if (style.italic()) s.setItalic(true);
        if (style.underlined()) s.setUnderlined(true);
        if (style.click() != null) s.setClickEvent(style.click().vanilla());
        for (Component part : parts) out.appendSibling(part.vanilla());
        return out;
    }

    @Override public boolean equals(Object o) {
        return this == o || o instanceof Component c && Objects.equals(text, c.text) && Objects.equals(key, c.key) && Arrays.equals(args, c.args) && parts.equals(c.parts) && style.equals(c.style);
    }
    @Override public int hashCode() { return 31 * (31 * Objects.hash(text, key) + Arrays.hashCode(args)) + parts.hashCode(); }
    @Override public String toString() { return getString(); }
}
