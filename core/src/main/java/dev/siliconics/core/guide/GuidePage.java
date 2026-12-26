package dev.siliconics.core.guide;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * A page of the guidebook.
 *
 * @param icon  the item drawn beside the title
 * @param items the items this page explains
 * @param order place within the category, lowest first
 */
public record GuidePage(String title, String icon, String category, int order, List<String> items, List<GuideBlock> blocks) {
    /** Every stretch of text, links and icons included, in reading order. */
    public List<Span> spans() {
        List<Span> out = new ArrayList<>();
        for (GuideBlock block : blocks) {
            switch (block) {
                case GuideBlock.Heading h -> out.addAll(h.spans());
                case GuideBlock.Paragraph p -> out.addAll(p.spans());
                case GuideBlock.Bullets b -> b.entries().forEach(out::addAll);
                case GuideBlock.Table t -> t.rows().forEach(row -> row.forEach(out::addAll));
                case GuideBlock.Code c -> c.lines().forEach(line -> out.add(Span.text(line, false)));
                case GuideBlock.Recipe r -> {}
                case GuideBlock.Picture p -> {}
                case GuideBlock.Scene s -> {}
            }
        }
        return out;
    }

    /** The words of the page without any markup. */
    public String plainText() {
        StringBuilder out = new StringBuilder();
        for (GuideBlock block : blocks) {
            GuidePage one = new GuidePage(title, icon, category, order, items, List.of(block));
            for (Span s : one.spans()) out.append(s.text()).append(block instanceof GuideBlock.Bullets || block instanceof GuideBlock.Table || block instanceof GuideBlock.Code ? " " : "");
            out.append('\n');
        }
        return out.toString();
    }

    /** Every item this page shows or explains. */
    public Set<String> allItems() {
        Set<String> out = new LinkedHashSet<>(items);
        out.add(icon);
        for (Span s : spans()) if (s.kind() == Span.Kind.ITEM || s.kind() == Span.Kind.ICON) out.add(s.target());
        return out;
    }
}
