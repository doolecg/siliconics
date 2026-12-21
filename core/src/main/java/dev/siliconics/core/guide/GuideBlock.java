package dev.siliconics.core.guide;

import java.util.List;

/** One piece of a guide page, from top to bottom. */
public sealed interface GuideBlock {
    record Heading(int level, List<Span> spans) implements GuideBlock {}
    record Paragraph(List<Span> spans) implements GuideBlock {}
    record Bullets(boolean numbered, List<List<Span>> entries) implements GuideBlock {}
    /** @param byId true if {@code id} names a recipe, false if it names the item made */
    record Recipe(boolean byId, String id) implements GuideBlock {}
    /** @param texture full path of the picture; {@code width} and {@code height} are in screen pixels */
    record Picture(String texture, int width, int height) implements GuideBlock {}
    record Scene(String id) implements GuideBlock {}
    /** Lines a player can type, drawn as they are. */
    record Code(String language, List<String> lines) implements GuideBlock {
        public Code(List<String> lines) { this("", lines); }
    }
    /** Rows of cells. The first row is the heading row. */
    record Table(List<List<List<Span>>> rows) implements GuideBlock {}
}
