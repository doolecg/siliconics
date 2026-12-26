package dev.siliconics.core.guide;

/**
 * A stretch of a line in a guide page.
 *
 * @param text   the words shown; empty for an icon
 * @param target the page id of a page link, the item id of an item link or icon, otherwise empty
 */
public record Span(Kind kind, String text, String target, boolean bold) {
    public enum Kind { TEXT, PAGE, ITEM, ICON }

    public static Span text(String text, boolean bold) { return new Span(Kind.TEXT, text, "", bold); }
    public static Span page(String text, String page, boolean bold) { return new Span(Kind.PAGE, text, page, bold); }
    public static Span item(String text, String item, boolean bold) { return new Span(Kind.ITEM, text, item, bold); }
    public static Span icon(String item) { return new Span(Kind.ICON, "", item, false); }
}
