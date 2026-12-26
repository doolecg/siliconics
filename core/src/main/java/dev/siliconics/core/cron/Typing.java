package dev.siliconics.core.cron;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Help for writing a script by hand: what can come next, how far a line is set in, and where a new step goes. */
public final class Typing {
    private static final String IN = "  ";
    private static final List<String> SIGNS = Arrays.stream(Task.Compare.values()).map(c -> c.sign).toList();

    /** What kind of thing can come next, besides the words. */
    public enum Slot { NONE, ITEM, FLUID, PLACE, HOST, CONTACT }
    /** @param typed the part of the word that is there already, in small letters */
    public record Next(Slot slot, List<String> words, String typed) {}
    /** A script and the place of the cursor in it. */
    public record Edited(String text, int cursor) {}

    private Typing() {}

    // ------------------------------------------------------------------ what comes next
    /** What fits at the cursor. */
    public static Next next(String text, int cursor) {
        int start = text.lastIndexOf('\n', cursor - 1) + 1;
        boolean first = Arrays.stream(text.substring(0, start).split("\n")).allMatch(l -> l.isBlank() || note(l));
        String line = text.substring(start, cursor);
        if (note(line)) return new Next(Slot.NONE, List.of(), "");
        List<String> words = new ArrayList<>(Arrays.asList(words(line)));
        boolean open = !words.isEmpty() && !Character.isWhitespace(line.charAt(line.length() - 1));
        String typed = open ? words.removeLast() : "";
        Next next = words.isEmpty() ? first ? some("every", "when") : some("move", "craft", "keep", "if", "else", "end", "signal", "echo", "warn", "mail", "send")
                : first ? trigger(words.getFirst(), words.subList(1, words.size())) : step(words.getFirst(), words.subList(1, words.size()));
        return new Next(next.slot, next.words, typed);
    }
    private static Next some(String... words) { return new Next(Slot.NONE, List.of(words), ""); }
    private static Next slot(Slot slot, String... words) { return new Next(slot, List.of(words), ""); }
    private static Next signs() { return new Next(Slot.NONE, SIGNS, ""); }

    private static Next trigger(String first, List<String> w) {
        int n = w.size();
        if (first.equals("when")) {
            if (n == 0) return some("computer", "signal", "message");
            if (w.getFirst().equals("computer")) return n == 1 ? some("starts") : n == 2 ? some("do") : some();
            return n == 1 ? w.getFirst().equals("message") ? some() : slot(Slot.HOST) : n == 2 ? some("do") : some();
        }
        if (!first.equals("every") || w.contains("do")) return some();
        if (n == 0) return some("hour", "day", "week");
        boolean counted = w.getFirst().matches("\\d+");
        if (counted && n == 1) return some("ticks", "seconds", "hours", "days", "weeks");
        String unit = w.get(counted ? 1 : 0);
        boolean week = unit.startsWith("week"), bare = n == (counted ? 2 : 1);
        if (w.getLast().equals("on")) return some("day");
        // A number is wanted.
        if (w.getLast().equals("at") || !bare && w.getLast().equals("day")) return some();
        if (w.contains("at") || !week && !unit.startsWith("day")) return some("do");
        return week && bare ? some("on", "at", "do") : some("at", "do");
    }

    private static Next step(String first, List<String> w) {
        if (first.equals("signal")) return w.isEmpty() ? slot(Slot.HOST) : w.size() == 1 ? some("on", "off") : some();
        if (first.equals("mail") || first.equals("send")) return w.isEmpty() ? slot(Slot.CONTACT) : some();
        if (!List.of("move", "craft", "keep", "if").contains(first)) return some();
        boolean test = first.equals("if");
        if (test && !w.isEmpty()) {
            if (w.getFirst().equals("signal")) return switch (w.size()) { case 1 -> slot(Slot.HOST); case 2 -> some("on", "off", "then"); case 3 -> some("then"); default -> some(); };
            if (w.getFirst().equals("worked") || w.getFirst().equals("failed")) return w.size() == 1 ? some("then") : some();
        }
        int at = 0;
        if (!test && !w.isEmpty() && (w.getFirst().equals("all") || w.getFirst().matches("\\d+"))) at++;
        boolean fluid = w.size() > at && w.get(at).equals("fluid");
        if (fluid) at++;
        // Words from the thing on.
        int n = w.size() - at;
        if (n == 0) {
            if (fluid) return slot(Slot.FLUID);
            return test ? slot(Slot.ITEM, "signal", "worked", "failed", "fluid") : at == 0 && first.equals("move") ? slot(Slot.ITEM, "all", "fluid") : slot(Slot.ITEM, "fluid");
        }
        return switch (first) {
            case "move" -> switch (n) { case 1 -> some("from"); case 3 -> some("to"); case 2, 4 -> slot(Slot.PLACE); default -> some(); };
            case "keep" -> switch (n) { case 1 -> some("in"); case 2 -> slot(Slot.PLACE); default -> some(); };
            case "if" -> {
                if (n == 1) yield some("in");
                // "in" and its place can be left out, and stand for the store.
                boolean in = w.get(at + 1).equals("in");
                if (in && n == 2) yield slot(Slot.PLACE);
                yield switch (n - (in ? 3 : 1)) { case 0 -> signs(); case 2 -> some("then"); default -> some(); };
            }
            default -> some();
        };
    }

    // ------------------------------------------------------------------ lines
    private static boolean note(String line) { return line.stripLeading().startsWith("#"); }
    private static String[] words(String line) { return line.isBlank() ? new String[0] : line.strip().toLowerCase(Locale.ROOT).split("\\s+"); }
    /** 1 for a line that others lie inside of, -1 for the end of one, or 0. */
    private static int opens(String line) {
        String[] w = words(line);
        return w.length == 0 ? 0 : switch (w[0]) { case "every", "when", "if" -> 1; case "end" -> -1; default -> 0; };
    }
    /** How deep the line after these lies. */
    private static int depth(List<String> lines) { return Math.max(0, lines.stream().mapToInt(Typing::opens).sum()); }
    private static int lineAt(String text, int cursor) { return (int) text.substring(0, cursor).chars().filter(c -> c == '\n').count(); }
    private static List<String> lines(String text) { return new ArrayList<>(Arrays.asList(text.split("\n", -1))); }

    /** What to write for a new line at the cursor: the line break and how far the next line is set in. */
    public static String lineBreak(String text, int cursor) { return "\n" + IN.repeat(depth(lines(text.substring(0, cursor)))); }

    /** Moves a line that says only end or else out to the line it belongs to. */
    public static Edited align(String text, int cursor) {
        List<String> lines = lines(text);
        int at = lineAt(text, cursor);
        String line = lines.get(at), word = line.strip().toLowerCase(Locale.ROOT);
        if (!word.equals("end") && !word.equals("else")) return new Edited(text, cursor);
        String to = IN.repeat(Math.max(0, depth(lines.subList(0, at)) - 1)) + line.strip();
        lines.set(at, to);
        return new Edited(String.join("\n", lines), cursor + to.length() - line.length());
    }

    /** Adds a step below the cursor. A condition comes with its end, and the cursor goes between the two. */
    public static Edited insert(String text, int cursor, String step) {
        List<String> lines = lines(text);
        int at = lineAt(text, cursor);
        // Nothing can come after the job's own end.
        if (depth(lines.subList(0, at + 1)) == 0) {
            int last = -1;
            for (int i = 0; i <= at; i++) if (opens(lines.get(i)) < 0) last = i;
            if (last > 0) at = last - 1;
        }
        boolean blank = lines.get(at).isBlank();
        int place = blank ? at : at + 1;
        String in = IN.repeat(depth(lines.subList(0, place)));
        if (blank) lines.remove(at);
        boolean inside = opens(step) > 0;
        lines.add(place, in + step);
        if (inside) {
            lines.add(place + 1, in + IN);
            lines.add(place + 2, in + "end");
        }
        int end = -1;
        for (int i = 0; i <= place + (inside ? 1 : 0); i++) end += lines.get(i).length() + 1;
        return new Edited(String.join("\n", lines), end);
    }
}
