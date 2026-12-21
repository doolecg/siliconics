package dev.siliconics.core.guide;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the Markdown of a guide page. Only what the book can draw is accepted: anything else is refused, so that a mistake is found
 * by the tests and not by a player.
 */
public final class GuideParser {
    private static final Pattern ID = Pattern.compile("([a-z0-9_.-]+:)?[a-z0-9_./-]+");
    private static final Pattern NAME = Pattern.compile("[a-z0-9_]+");
    private static final Pattern NUMBERED = Pattern.compile("\\d+\\. (.*)");
    private static final Pattern LINK = Pattern.compile("\\[([^\\[\\]]*)]\\(([^()]*)\\)");
    private static final Pattern SIZE = Pattern.compile("(\\d{1,3})x(\\d{1,3})");
    private static final List<String> BLOCKS = List.of("{recipe:", "{recipeid:", "{picture:", "{scene:");
    /** The line before and after a script. */
    private static final String FENCE = "```";
    /** Size of a picture that does not give one. */
    private static final int PICTURE = 48;

    private final String file;
    private final List<String> lines;
    private final List<GuideBlock> out = new ArrayList<>();
    private int at;

    private GuideParser(String file, String text) {
        this.file = file;
        this.lines = text.lines().toList();
    }

    public static GuidePage parse(String file, String text) { return new GuideParser(file, text).page(); }

    private GuideSyntaxException fail(int line, String problem) { return new GuideSyntaxException(file, line + 1, problem); }

    private GuidePage page() {
        if (lines.isEmpty() || !lines.getFirst().equals("---")) throw fail(0, "a page starts with front matter between two --- lines");
        Map<String, String> head = new HashMap<>();
        Map<String, Integer> where = new HashMap<>();
        for (at = 1; at < lines.size() && !lines.get(at).equals("---"); at++) {
            int colon = lines.get(at).indexOf(':');
            String key = colon < 0 ? lines.get(at) : lines.get(at).substring(0, colon).trim();
            if (colon < 0 || !List.of("title", "icon", "category", "order", "items").contains(key)) throw fail(at, "unknown front matter key \"" + key + "\"");
            if (head.put(key, lines.get(at).substring(colon + 1).trim()) != null) throw fail(at, "\"" + key + "\" is given twice");
            where.put(key, at);
            if (key.equals("order") && !head.get(key).matches("-?[0-9]{1,6}")) throw fail(at, "order is not a whole number");
        }
        if (at >= lines.size()) throw fail(at - 1, "the front matter is not closed with ---");
        for (String key : List.of("title", "icon", "category", "order")) if (head.getOrDefault(key, "").isEmpty()) throw fail(at, "the front matter has no " + key);
        int order = Integer.parseInt(head.get("order"));
        String icon = id(head.get("icon"), where.get("icon"), "item");
        List<String> items = new ArrayList<>();
        for (String s : head.getOrDefault("items", "").split(",")) if (!s.isBlank()) items.add(id(s.trim(), where.get("items"), "item"));
        String category = head.get("category");
        if (!NAME.matcher(category).matches()) throw fail(where.get("category"), "\"" + category + "\" is not a category name");
        at++;
        body();
        return new GuidePage(head.get("title"), icon, category, order, List.copyOf(items), List.copyOf(out));
    }

    private void body() {
        while (at < lines.size()) {
            String line = lines.get(at);
            if (line.isBlank()) at++;
            else if (line.startsWith(FENCE)) code();
            else if (line.startsWith("#")) heading(line);
            else if (BLOCKS.stream().anyMatch(line::startsWith)) directive(line);
            else if (line.startsWith("|")) table();
            else if (bullet(line) != null) bullets();
            else paragraph();
        }
    }

    private void heading(String line) {
        int level = line.startsWith("## ") ? 2 : line.startsWith("# ") ? 1 : 0;
        if (level == 0) throw fail(at, "a heading starts with \"# \" or \"## \"");
        out.add(new GuideBlock.Heading(level, new Inline(line.substring(level + 1).trim(), at).spans()));
        at++;
    }

    private void code() {
        int start = at++;
        while (at < lines.size() && !lines.get(at).startsWith(FENCE)) at++;
        if (at >= lines.size()) throw fail(start, FENCE + " is not closed");
        String language = lines.get(start).substring(FENCE.length()).strip();
        out.add(new GuideBlock.Code(language, List.copyOf(lines.subList(start + 1, at++))));
    }

    private void directive(String line) {
        String s = line.stripTrailing();
        if (!s.endsWith("}") || s.indexOf('}') != s.length() - 1) throw fail(at, "a recipe, picture or scene stands on its own line");
        int colon = s.indexOf(':');
        String name = s.substring(1, colon), value = s.substring(colon + 1, s.length() - 1).trim();
        switch (name) {
            case "recipe" -> out.add(new GuideBlock.Recipe(false, id(value, at, "item")));
            case "recipeid" -> out.add(new GuideBlock.Recipe(true, id(value, at, "recipe")));
            case "scene" -> {
                if (!NAME.matcher(value).matches()) throw fail(at, "\"" + value + "\" is not a scene name");
                out.add(new GuideBlock.Scene(value));
            }
            default -> picture(value);
        }
        at++;
    }

    private void picture(String value) {
        String[] parts = value.split(" +");
        int width = PICTURE, height = PICTURE;
        if (parts.length > 2) throw fail(at, "a picture takes a path and a size such as 64x32");
        if (parts.length == 2) {
            Matcher m = SIZE.matcher(parts[1]);
            if (!m.matches()) throw fail(at, "\"" + parts[1] + "\" is not a picture size such as 64x32");
            width = Integer.parseInt(m.group(1));
            height = Integer.parseInt(m.group(2));
        }
        String path = id(parts[0], at, "picture");
        int colon = path.indexOf(':');
        out.add(new GuideBlock.Picture(path.substring(0, colon) + ":textures/" + path.substring(colon + 1) + ".png", width, height));
    }

    private void table() {
        int start = at;
        List<List<List<Span>>> rows = new ArrayList<>();
        for (; at < lines.size() && lines.get(at).startsWith("|"); at++) {
            String line = lines.get(at).stripTrailing();
            if (line.length() < 2 || !line.endsWith("|")) throw fail(at, "a table row ends with |");
            String[] cells = line.substring(1, line.length() - 1).split("\\|", -1);
            if (at == start + 1) {
                for (String c : cells) if (!c.trim().matches("-{3,}")) throw fail(at, "the second row of a table is |---|");
            } else {
                List<List<Span>> row = new ArrayList<>();
                for (String c : cells) row.add(new Inline(c.trim(), at).spans());
                rows.add(List.copyOf(row));
            }
            if (!rows.isEmpty() && cells.length != rows.getFirst().size()) throw fail(at, "the row has " + cells.length + " columns, not " + rows.getFirst().size());
        }
        if (at < start + 2) throw fail(start, "a table needs a heading row and a |---| row");
        out.add(new GuideBlock.Table(List.copyOf(rows)));
    }

    /** The text of a list entry, or null if the line does not start one. */
    private static String bullet(String line) {
        if (line.startsWith("- ")) return line.substring(2);
        Matcher m = NUMBERED.matcher(line);
        return m.matches() ? m.group(1) : null;
    }

    private void bullets() {
        boolean numbered = !lines.get(at).startsWith("- ");
        List<List<Span>> entries = new ArrayList<>();
        while (at < lines.size() && bullet(lines.get(at)) != null && numbered != lines.get(at).startsWith("- ")) {
            Inline text = new Inline(bullet(lines.get(at)).trim(), at);
            for (at++; at < lines.size() && lines.get(at).startsWith("  ") && !lines.get(at).isBlank(); at++) text.add(lines.get(at).trim(), at);
            entries.add(text.spans());
        }
        out.add(new GuideBlock.Bullets(numbered, List.copyOf(entries)));
    }

    private void paragraph() {
        Inline text = new Inline(lines.get(at).trim(), at);
        for (at++; at < lines.size() && !starts(lines.get(at)); at++) text.add(lines.get(at).trim(), at);
        out.add(new GuideBlock.Paragraph(text.spans()));
    }

    private static boolean starts(String line) {
        return line.isBlank() || line.startsWith("#") || line.startsWith("|") || line.startsWith("- ") || line.startsWith(FENCE) || NUMBERED.matcher(line).matches() || BLOCKS.stream().anyMatch(line::startsWith);
    }

    private String id(String value, int line, String kind) {
        if (!ID.matcher(value).matches()) throw fail(line, "\"" + value + "\" is not an id of a " + kind);
        return value.indexOf(':') < 0 ? "siliconics:" + value : value;
    }

    /** One run of text that may come from several lines, so that a problem can still name the right one. */
    private final class Inline {
        private final StringBuilder text;
        /** Where each line after the first starts in {@link #text}. */
        private final List<int[]> starts = new ArrayList<>();
        private final int first;
        private final List<Span> spans = new ArrayList<>();
        private final StringBuilder words = new StringBuilder();
        private boolean bold;

        Inline(String line, int number) { text = new StringBuilder(line); first = number; }

        void add(String line, int number) {
            text.append(' ');
            starts.add(new int[] {text.length(), number});
            text.append(line);
        }

        private int line(int offset) {
            int out = first;
            for (int[] s : starts) if (s[0] <= offset) out = s[1];
            return out;
        }

        private void flush() {
            if (!words.isEmpty()) spans.add(Span.text(words.toString(), bold));
            words.setLength(0);
        }

        List<Span> spans() {
            String s = text.toString();
            if (s.startsWith(">")) throw fail(first, "quotes, written with >, are not known");
            if (s.startsWith("* ")) throw fail(first, "a list entry starts with \"- \", not *");
            int boldAt = 0;
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (s.startsWith("**", i)) {
                    flush();
                    bold = !bold;
                    boldAt = i++;
                } else if (s.startsWith("![", i)) {
                    throw fail(line(i), "images are written {picture:path}, not ![");
                } else if (c == '[') {
                    Matcher m = LINK.matcher(s).region(i, s.length());
                    if (!m.lookingAt()) throw fail(line(i), "[ is only used for a link, written [words](page:name) or [words](item:name)");
                    flush();
                    link(m.group(1), m.group(2), line(i));
                    i = m.end() - 1;
                } else if (c == '{') {
                    int end = s.indexOf('}', i);
                    String inside = end < 0 ? s.substring(i + 1) : s.substring(i + 1, end);
                    if (end < 0 || !inside.startsWith("item:")) {
                        if (BLOCKS.stream().anyMatch(("{" + inside)::startsWith)) throw fail(line(i), "a recipe, picture or scene stands on its own line");
                        throw fail(line(i), "unknown element {" + inside + "}");
                    }
                    flush();
                    spans.add(Span.icon(id(inside.substring(5), line(i), "item")));
                    i = end;
                } else if (c == '`') {
                    int end = s.indexOf('`', i + 1);
                    if (end <= i + 1) throw fail(line(i), "` is not closed");
                    flush();
                    // What a player types stands out from the words round it.
                    spans.add(Span.text(s.substring(i + 1, end), true));
                    i = end;
                } else if (c == '*' || c == ']' || c == '}' || c == '<' && i + 1 < s.length() && (Character.isLetter(s.charAt(i + 1)) || s.charAt(i + 1) == '/' || s.charAt(i + 1) == '!')) {
                    throw fail(line(i), c + " is not known here");
                } else {
                    words.append(c);
                }
            }
            if (bold) throw fail(line(boldAt), "** is not closed");
            flush();
            return List.copyOf(spans);
        }

        private void link(String label, String to, int line) {
            int colon = to.indexOf(':');
            String kind = colon < 0 ? "" : to.substring(0, colon), name = to.substring(colon + 1);
            if (label.isBlank()) throw fail(line, "a link needs words");
            if (label.contains("*") || label.contains("{") || label.contains("`")) throw fail(line, "the words of a link are plain text");
            if (kind.equals("page") && NAME.matcher(name).matches()) spans.add(Span.page(label, name, bold));
            else if (kind.equals("item")) spans.add(Span.item(label, id(name, line, "item"), bold));
            else throw fail(line, "a link goes to page: or item:, not \"" + to + "\"");
        }
    }
}
